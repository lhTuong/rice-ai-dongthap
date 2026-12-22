package vn.dongthap.riceai.diagnosis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.diagnosis.DiagnosisDtos.*;
import vn.dongthap.riceai.diagnosis.DiagnosisMessageDtos.DiagnosisRequestMessage;
import vn.dongthap.riceai.diagnosis.DiagnosisMessageDtos.DiagnosisResultMessage;
import vn.dongthap.riceai.field.CropStatus;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldCrop;
import vn.dongthap.riceai.field.FieldCropRepository;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.notification.FcmPushService;
import vn.dongthap.riceai.protocol.DiseaseClass;
import vn.dongthap.riceai.protocol.DiseaseClassRepository;
import vn.dongthap.riceai.protocol.ProtocolDtos.ProtocolResponse;
import vn.dongthap.riceai.protocol.SeverityLevel;
import vn.dongthap.riceai.protocol.TreatmentProtocol;
import vn.dongthap.riceai.protocol.TreatmentProtocolRepository;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.storage.MinioStorageService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DiagnosisService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final DiagnosisRepository diagnosisRepository;
    private final FieldService fieldService;
    private final FieldCropRepository fieldCropRepository;
    private final DiseaseClassRepository diseaseClassRepository;
    private final TreatmentProtocolRepository protocolRepository;
    private final MinioStorageService minioStorageService;
    private final DiagnosisProducer diagnosisProducer;
    private final FcmPushService fcmPushService;
    private final DiagnosisProperties properties;

    @Value("${app.rabbitmq.simulate-enabled:true}")
    private boolean simulateEnabled;

    @Transactional
    public DiagnosisResponse submitDiagnosis(
            Long fieldId,
            MultipartFile image,
            SourceMode sourceMode,
            CustomUserDetails currentUser) {
        Field field = fieldService.findAndAuthorize(fieldId, currentUser);
        Optional<FieldCrop> activeCrop = fieldCropRepository
                .findFirstByFieldIdAndStatusOrderBySowingDateDesc(fieldId, CropStatus.ACTIVE);

        String jobId = UUID.randomUUID().toString();
        String imageKey = minioStorageService.uploadDiagnosisImage(
                field.getCooperativeId(), fieldId, jobId, image);

        Diagnosis diagnosis = Diagnosis.builder()
                .jobId(jobId)
                .fieldId(field.getId())
                .fieldCropId(activeCrop.map(FieldCrop::getId).orElse(null))
                .cooperativeId(field.getCooperativeId())
                .submittedBy(currentUser.getId())
                .sourceMode(sourceMode != null ? sourceMode : SourceMode.ONLINE)
                .imageKey(imageKey)
                .status(DiagnosisStatus.PENDING)
                .reviewStatus(ReviewStatus.NOT_REQUIRED)
                .build();

        Diagnosis saved = diagnosisRepository.save(diagnosis);

        Long nssDays = activeCrop
                .map(c -> Math.max(0L, ChronoUnit.DAYS.between(c.getSowingDate(), LocalDate.now(VN_ZONE))))
                .orElse(null);

        DiagnosisRequestMessage message = DiagnosisRequestMessage.builder()
                .jobId(saved.getJobId())
                .diagnosisId(saved.getId())
                .fieldId(saved.getFieldId())
                .fieldCropId(saved.getFieldCropId())
                .cooperativeId(saved.getCooperativeId())
                .imageBucket(minioStorageService.getImagesBucket())
                .imageKey(saved.getImageKey())
                .sowingDate(activeCrop.map(c -> c.getSowingDate().toString()).orElse(null))
                .nssDays(nssDays)
                .requestedAt(OffsetDateTime.now(VN_ZONE).toString())
                .build();

        diagnosisProducer.sendDiagnosisRequest(message);
        return toResponse(saved, null, null);
    }

    /**
     * Xử lý kết quả trả về từ RabbitMQ result.q theo 4 vùng quyết định nông học (Non-blocking Human-in-the-Loop):
     * - Vùng 1 (calibrated_confidence < 0.60): Từ chối kết luận an toàn (protocol_id = NULL, PENDING_REVIEW)
     * - Vùng 2 (GREEN: >= 0.85 & NONE/LIGHT): Trả ngay kết quả + phác đồ (NOT_REQUIRED)
     * - Vùng 3 (YELLOW: 0.60–0.85 hoặc MEDIUM): Trả ngay tham khảo + đẩy PENDING_REVIEW
     * - Vùng 4 (RED: HEAVY hoặc Rầy nâu nguy hiểm / alert RED): Cảnh báo khẩn + đẩy PENDING_REVIEW ưu tiên cao
     */
    @Transactional
    public void processDiagnosisResult(DiagnosisResultMessage msg) {
        if (msg == null || (msg.diagnosisId() == null && !StringUtils.hasText(msg.jobId()))) {
            throw new IllegalArgumentException("Payload kết quả AI thiếu cả diagnosis_id lẫn job_id");
        }

        Diagnosis diagnosis = (msg.diagnosisId() != null
                ? diagnosisRepository.findById(msg.diagnosisId())
                : diagnosisRepository.findByJobId(msg.jobId()))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Không tìm thấy bản ghi chẩn đoán (diagnosisId=" + msg.diagnosisId()
                                + ", jobId=" + msg.jobId() + ") — sẽ retry và đẩy vào DLQ"));

        DiagnosisStatus status = parseEnum(DiagnosisStatus.class, msg.status(), DiagnosisStatus.COMPLETED);
        diagnosis.setStatus(status);
        diagnosis.setGatekeeperPassed(msg.gatekeeperPassed());
        diagnosis.setGradcamKey(msg.gradcamKey());
        diagnosis.setModelVersion(msg.modelVersion());
        diagnosis.setLatencyMs(msg.latencyMs());
        diagnosis.setRawConfidence(msg.rawConfidence());
        diagnosis.setCalibratedConfidence(msg.calibratedConfidence());
        diagnosis.setLesionPercent(msg.lesionPercent());

        if (status == DiagnosisStatus.REJECTED_IMAGE || status == DiagnosisStatus.FAILED) {
            diagnosis.setProtocolId(null);
            diagnosis.setReviewStatus(ReviewStatus.NOT_REQUIRED);
            diagnosisRepository.save(diagnosis);
            fcmPushService.sendToUser(
                    diagnosis.getSubmittedBy(),
                    "Ảnh lá lúa chưa đạt yêu cầu",
                    StringUtils.hasText(msg.gatekeeperReason())
                            ? msg.gatekeeperReason()
                            : "Vui lòng chụp lại lá lúa rõ nét hơn ngoài ánh sáng tự nhiên.",
                    Map.of("type", "DIAGNOSIS_REJECTED", "diagnosisId", String.valueOf(diagnosis.getId())));
            return;
        }

        DiseaseClass disease = StringUtils.hasText(msg.predictedClassCode())
                ? diseaseClassRepository.findByCode(msg.predictedClassCode().trim())
                .orElseThrow(() -> new IllegalArgumentException("Mã bệnh không hợp lệ: " + msg.predictedClassCode()))
                : null;

        SeverityLevel severity = parseEnum(SeverityLevel.class, msg.severityLevel(),
                (disease != null && disease.getId() == 0) ? SeverityLevel.NONE : SeverityLevel.LIGHT);
        AlertLevel incomingAlert = parseEnum(AlertLevel.class, msg.alertLevel(), null);

        diagnosis.setPredictedClassId(disease != null ? disease.getId() : null);
        diagnosis.setSeverityLevel(severity);

        BigDecimal conf = msg.calibratedConfidence();
        BigDecimal abstainThreshold = properties.getAbstainConfidenceThreshold();
        BigDecimal highThreshold = properties.getHighConfidenceThreshold();

        boolean isLowConfidenceAbstain = (conf != null && conf.compareTo(abstainThreshold) < 0);
        boolean isHighRiskRed = (severity == SeverityLevel.HEAVY)
                || (incomingAlert == AlertLevel.RED)
                || (disease != null && "Brown_Planthopper".equals(disease.getCode()) && severity != SeverityLevel.NONE);
        boolean isHighConfidenceGreen = !isLowConfidenceAbstain && !isHighRiskRed
                && (conf != null && conf.compareTo(highThreshold) >= 0)
                && (severity == SeverityLevel.NONE || severity == SeverityLevel.LIGHT);

        if (isLowConfidenceAbstain) {
            // Vùng 1: Từ chối kết luận an toàn — TUYỆT ĐỐI KHÔNG gắn phác đồ thuốc BVTV
            diagnosis.setProtocolId(null);
            diagnosis.setAlertLevel(AlertLevel.YELLOW);
            diagnosis.setReviewStatus(ReviewStatus.PENDING_REVIEW);
        } else if (isHighRiskRed) {
            // Vùng 4: Cảnh báo đỏ + đẩy hậu kiểm ưu tiên cao
            diagnosis.setProtocolId(resolveProtocolId(disease, severity));
            diagnosis.setAlertLevel(AlertLevel.RED);
            diagnosis.setReviewStatus(ReviewStatus.PENDING_REVIEW);
        } else if (isHighConfidenceGreen) {
            // Vùng 2: Tin cậy cao mức nhẹ/khỏe
            diagnosis.setProtocolId(resolveProtocolId(disease, severity));
            diagnosis.setAlertLevel(AlertLevel.GREEN);
            diagnosis.setReviewStatus(ReviewStatus.NOT_REQUIRED);
        } else {
            // Vùng 3: Cần theo dõi / hậu kiểm song song bởi cán bộ HTX
            diagnosis.setProtocolId(resolveProtocolId(disease, severity));
            diagnosis.setAlertLevel(AlertLevel.YELLOW);
            diagnosis.setReviewStatus(ReviewStatus.PENDING_REVIEW);
        }

        Diagnosis saved = diagnosisRepository.save(diagnosis);

        String title = isLowConfidenceAbstain
                ? "Cần kiểm tra lại ảnh lá lúa"
                : "Đã có kết quả chẩn đoán lúa";
        String body = buildAdvisoryNotice(saved, disease);
        fcmPushService.sendToUser(
                saved.getSubmittedBy(),
                title,
                body,
                Map.of(
                        "type", "DIAGNOSIS_COMPLETED",
                        "diagnosisId", String.valueOf(saved.getId()),
                        "alertLevel", saved.getAlertLevel().name(),
                        "abstained", String.valueOf(isLowConfidenceAbstain)
                ));
    }

    @Transactional
    public DiagnosisResponse reviewDiagnosis(Long id, ReviewDiagnosisRequest req, CustomUserDetails currentUser) {
        if (req.reviewStatus() != ReviewStatus.CONFIRMED && req.reviewStatus() != ReviewStatus.CORRECTED) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "Trạng thái rà soát chỉ nhận CONFIRMED hoặc CORRECTED");
        }

        Diagnosis diagnosis = findAndAuthorize(id, currentUser);
        if (diagnosis.getStatus() != DiagnosisStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Chỉ được rà soát các ca chẩn đoán đã hoàn tất (COMPLETED)");
        }

        if (req.reviewStatus() == ReviewStatus.CORRECTED) {
            if (req.correctedClassId() != null) {
                DiseaseClass corrected = diseaseClassRepository.findById(req.correctedClassId())
                        .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                                "Không tìm thấy loại bệnh với ID: " + req.correctedClassId()));
                diagnosis.setPredictedClassId(corrected.getId());
            }
            if (req.correctedSeverityLevel() != null) {
                diagnosis.setSeverityLevel(req.correctedSeverityLevel());
            }
        }

        // Sau khi cán bộ kỹ thuật xác nhận/hiệu chỉnh, gắn lại phác đồ chuẩn (kể cả ca từng bị Abstain < 0.60)
        if (diagnosis.getPredictedClassId() != null) {
            DiseaseClass dc = diseaseClassRepository.findById(diagnosis.getPredictedClassId()).orElse(null);
            diagnosis.setProtocolId(resolveProtocolId(dc,
                    diagnosis.getSeverityLevel() != null ? diagnosis.getSeverityLevel() : SeverityLevel.LIGHT));
        }

        diagnosis.setReviewStatus(req.reviewStatus());
        diagnosis.setReviewedBy(currentUser.getId());
        diagnosis.setReviewNote(req.reviewNote().trim());

        Diagnosis saved = diagnosisRepository.save(diagnosis);
        DiseaseClass dc = saved.getPredictedClassId() != null
                ? diseaseClassRepository.findById(saved.getPredictedClassId()).orElse(null)
                : null;
        TreatmentProtocol protocol = saved.getProtocolId() != null
                ? protocolRepository.findById(saved.getProtocolId()).orElse(null)
                : null;

        String actionText = req.reviewStatus() == ReviewStatus.CONFIRMED ? "đã xác nhận" : "đã hiệu chỉnh";
        fcmPushService.sendToUser(
                saved.getSubmittedBy(),
                "Cán bộ HTX " + actionText + " kết quả chẩn đoán",
                "Kết quả: " + (dc != null ? dc.getNameVi() : "N/A") + ". Ghi chú: " + saved.getReviewNote(),
                Map.of(
                        "type", "DIAGNOSIS_REVIEWED",
                        "diagnosisId", String.valueOf(saved.getId()),
                        "reviewStatus", saved.getReviewStatus().name()
                ));

        return toResponse(saved, dc, protocol);
    }

    public void simulateResult(SimulateResultRequest req) {
        if (!simulateEnabled) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Endpoint giả lập đã bị tắt trên môi trường này");
        }
        if (Boolean.TRUE.equals(req.forcePoisonMessage())) {
            DiagnosisResultMessage poison = DiagnosisResultMessage.builder()
                    .jobId("poison-" + UUID.randomUUID())
                    .diagnosisId(99999999L)
                    .status("COMPLETED")
                    .predictedClassCode("Blast")
                    .calibratedConfidence(new BigDecimal("0.9000"))
                    .severityLevel("MEDIUM")
                    .modelVersion("dlq-poison-test")
                    .processedAt(OffsetDateTime.now(VN_ZONE).toString())
                    .build();
            diagnosisProducer.sendSimulatedResult(poison);
            return;
        }

        DiagnosisResultMessage msg = DiagnosisResultMessage.builder()
                .jobId(req.jobId())
                .diagnosisId(req.diagnosisId())
                .status(StringUtils.hasText(req.status()) ? req.status() : "COMPLETED")
                .gatekeeperPassed(req.gatekeeperPassed() != null ? req.gatekeeperPassed() : Boolean.TRUE)
                .gatekeeperReason(req.gatekeeperReason())
                .predictedClassCode(StringUtils.hasText(req.predictedClassCode()) ? req.predictedClassCode() : "Blast")
                .rawConfidence(req.rawConfidence() != null ? req.rawConfidence() : new BigDecimal("0.9200"))
                .calibratedConfidence(req.calibratedConfidence() != null ? req.calibratedConfidence() : new BigDecimal("0.8800"))
                .lesionPercent(req.lesionPercent() != null ? req.lesionPercent() : new BigDecimal("14.50"))
                .severityLevel(req.severityLevel() != null ? req.severityLevel().name() : SeverityLevel.MEDIUM.name())
                .alertLevel(req.alertLevel() != null ? req.alertLevel().name() : null)
                .gradcamBucket(minioStorageService.getGradcamBucket())
                .gradcamKey(req.gradcamKey())
                .modelVersion(StringUtils.hasText(req.modelVersion()) ? req.modelVersion() : "stub-v0.1")
                .temperatureUsed(new BigDecimal("1.00"))
                .latencyMs(req.latencyMs() != null ? req.latencyMs() : 520)
                .processedAt(OffsetDateTime.now(VN_ZONE).toString())
                .build();
        diagnosisProducer.sendSimulatedResult(msg);
    }

    @Transactional(readOnly = true)
    public PageResponse<DiagnosisResponse> list(
            CustomUserDetails currentUser,
            Long fieldId,
            DiagnosisStatus status,
            AlertLevel alertLevel,
            ReviewStatus reviewStatus,
            Pageable pageable) {
        Long coopFilter = null;
        Long userFilter = null;
        if (SecurityUtils.isCoopAdmin(currentUser)) {
            coopFilter = currentUser.getCooperativeId();
        } else if (SecurityUtils.isFarmer(currentUser)) {
            userFilter = currentUser.getId();
        }

        Page<Diagnosis> page = diagnosisRepository.search(
                coopFilter, userFilter, fieldId, status, alertLevel, reviewStatus, pageable);

        Map<Byte, DiseaseClass> diseaseMap = diseaseClassRepository.findAll().stream()
                .collect(Collectors.toMap(DiseaseClass::getId, Function.identity()));
        Map<Long, TreatmentProtocol> protoMap = protocolRepository.findAllById(
                        page.getContent().stream()
                                .map(Diagnosis::getProtocolId)
                                .filter(p -> p != null)
                                .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(TreatmentProtocol::getId, Function.identity()));

        return PageResponse.from(page, d -> toResponse(
                d,
                d.getPredictedClassId() != null ? diseaseMap.get(d.getPredictedClassId()) : null,
                d.getProtocolId() != null ? protoMap.get(d.getProtocolId()) : null));
    }

    @Transactional(readOnly = true)
    public DiagnosisResponse getById(Long id, CustomUserDetails currentUser) {
        Diagnosis d = findAndAuthorize(id, currentUser);
        DiseaseClass dc = d.getPredictedClassId() != null
                ? diseaseClassRepository.findById(d.getPredictedClassId()).orElse(null)
                : null;
        TreatmentProtocol protocol = d.getProtocolId() != null
                ? protocolRepository.findById(d.getProtocolId()).orElse(null)
                : null;
        return toResponse(d, dc, protocol);
    }

    private Diagnosis findAndAuthorize(Long id, CustomUserDetails user) {
        Diagnosis d = diagnosisRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy ca chẩn đoán với ID: " + id));
        if (SecurityUtils.isSystemAdmin(user)) {
            return d;
        }
        if (SecurityUtils.isCoopAdmin(user)) {
            if (user.getCooperativeId() == null || !d.getCooperativeId().equals(user.getCooperativeId())) {
                throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
            }
            return d;
        }
        if (!d.getSubmittedBy().equals(user.getId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền xem ca chẩn đoán này");
        }
        return d;
    }

    private Long resolveProtocolId(DiseaseClass disease, SeverityLevel severity) {
        if (disease == null) {
            return null;
        }
        return protocolRepository.findFirstByDiseaseClassIdAndSeverityLevelAndIsActiveTrue(disease.getId(), severity)
                .or(() -> protocolRepository.findFirstByDiseaseClassIdAndIsActiveTrueOrderByVersionDescIdAsc(disease.getId()))
                .map(TreatmentProtocol::getId)
                .orElse(null);
    }

    private boolean isAbstained(Diagnosis d) {
        return d.getStatus() == DiagnosisStatus.COMPLETED
                && d.getCalibratedConfidence() != null
                && d.getCalibratedConfidence().compareTo(properties.getAbstainConfidenceThreshold()) < 0
                && d.getReviewStatus() != ReviewStatus.CONFIRMED
                && d.getReviewStatus() != ReviewStatus.CORRECTED;
    }

    private String buildAdvisoryNotice(Diagnosis d, DiseaseClass dc) {
        if (d.getStatus() == DiagnosisStatus.PENDING || d.getStatus() == DiagnosisStatus.PROCESSING) {
            return "Ảnh đang được xếp hàng chờ mô hình AI xử lý.";
        }
        if (d.getStatus() == DiagnosisStatus.REJECTED_IMAGE) {
            return "Ảnh không đạt chất lượng (mờ/thiếu sáng/không phải lá lúa). Vui lòng chụp lại.";
        }
        if (d.getStatus() == DiagnosisStatus.FAILED) {
            return "Không thể hoàn tất chẩn đoán cho ảnh này. Vui lòng thử lại sau.";
        }
        if (isAbstained(d)) {
            return "AI chưa đủ cơ sở kết luận (độ tự tin hiệu chuẩn < 60%). Không tự ý phun thuốc BVTV; "
                    + "vui lòng chụp lại rõ nét hơn hoặc chờ cán bộ kỹ thuật HTX kiểm tra bổ sung.";
        }
        if (d.getReviewStatus() == ReviewStatus.CONFIRMED) {
            return "Kết quả đã được cán bộ kỹ thuật HTX xác nhận"
                    + (StringUtils.hasText(d.getReviewNote()) ? ": " + d.getReviewNote() : ".");
        }
        if (d.getReviewStatus() == ReviewStatus.CORRECTED) {
            return "Kết quả đã được cán bộ kỹ thuật HTX hiệu chỉnh"
                    + (StringUtils.hasText(d.getReviewNote()) ? ": " + d.getReviewNote() : ".");
        }
        String name = dc != null ? dc.getNameVi() : "chưa rõ";
        if (d.getAlertLevel() == AlertLevel.RED) {
            return "CẢNH BÁO ĐỎ (" + name + "): Áp dụng ngay biện pháp xử lý sơ cấp an toàn; "
                    + "ca bệnh đã được chuyển ưu tiên cao lên HTX để hỗ trợ khoanh vùng ổ dịch.";
        }
        if (d.getAlertLevel() == AlertLevel.YELLOW) {
            return "Kết quả sơ bộ: " + name + " (tham khảo). Đã tự động chuyển thêm cho cán bộ HTX kiểm tra song song.";
        }
        return "Kết quả có độ tin cậy cao: " + name + ". Vui lòng tham khảo phác đồ theo nguyên tắc IPM / 4 đúng.";
    }

    private DiagnosisResponse toResponse(Diagnosis d, DiseaseClass dc, TreatmentProtocol protocol) {
        ProtocolResponse protoRes = (protocol != null && !isAbstained(d))
                ? ProtocolResponse.from(protocol, dc)
                : null;
        return DiagnosisResponse.builder()
                .id(d.getId())
                .jobId(d.getJobId())
                .fieldId(d.getFieldId())
                .fieldCropId(d.getFieldCropId())
                .cooperativeId(d.getCooperativeId())
                .submittedBy(d.getSubmittedBy())
                .sourceMode(d.getSourceMode())
                .imageKey(d.getImageKey())
                .imageUrl(minioStorageService.getPresignedUrl(minioStorageService.getImagesBucket(), d.getImageKey()))
                .gradcamKey(d.getGradcamKey())
                .gradcamUrl(minioStorageService.getPresignedUrl(minioStorageService.getGradcamBucket(), d.getGradcamKey()))
                .gatekeeperPassed(d.getGatekeeperPassed())
                .predictedClassId(d.getPredictedClassId())
                .predictedClassCode(dc != null ? dc.getCode() : null)
                .predictedClassVi(dc != null ? dc.getNameVi() : null)
                .rawConfidence(d.getRawConfidence())
                .calibratedConfidence(d.getCalibratedConfidence())
                .lesionPercent(d.getLesionPercent())
                .severityLevel(d.getSeverityLevel())
                .alertLevel(d.getAlertLevel())
                .abstained(isAbstained(d))
                .advisoryNotice(buildAdvisoryNotice(d, dc))
                .protocolId(isAbstained(d) ? null : d.getProtocolId())
                .protocol(protoRes)
                .status(d.getStatus())
                .reviewStatus(d.getReviewStatus())
                .reviewedBy(d.getReviewedBy())
                .reviewNote(d.getReviewNote())
                .modelVersion(d.getModelVersion())
                .latencyMs(d.getLatencyMs())
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumType, String value, E fallback) {
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumType, value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
