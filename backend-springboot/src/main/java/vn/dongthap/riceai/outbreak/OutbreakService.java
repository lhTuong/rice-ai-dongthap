package vn.dongthap.riceai.outbreak;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.diagnosis.AlertLevel;
import vn.dongthap.riceai.diagnosis.DiagnosisProperties;
import vn.dongthap.riceai.diagnosis.DiagnosisRepository;
import vn.dongthap.riceai.diagnosis.DiagnosisRepository.OutbreakRowProjection;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.outbreak.OutbreakDtos.*;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.SecurityUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OutbreakService {

    private final DiagnosisRepository diagnosisRepository;
    private final FieldService fieldService;
    private final DiagnosisProperties diagnosisProperties;

    /**
     * Quét ổ dịch không gian MySQL 8.0 Spatial (ST_Distance_Sphere) xuyên ranh giới HTX (1-5 km).
     * Bảo mật PII: tuyệt đối KHÔNG trả tên chủ ruộng, SĐT hay mã/tên thửa của hộ/HTX khác;
     * tọa độ của các ruộng khác được làm tròn 3 chữ số thập phân (~110 m).
     * Chất lượng dữ liệu: chỉ tính các ca calibrated_confidence >= 0.60 hoặc đã được cán bộ HTX xác nhận/hiệu chỉnh.
     */
    @Transactional(readOnly = true)
    public NearbyOutbreakResponse getNearbyOutbreaks(
            Long fieldId,
            double radiusKm,
            int days,
            CustomUserDetails currentUser) {
        if (radiusKm < 1.0 || radiusKm > 5.0) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Bán kính quét ổ dịch phải từ 1 đến 5 km");
        }
        if (days < 1 || days > 30) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Khoảng thời gian quét phải từ 1 đến 30 ngày");
        }

        Field targetField = fieldService.findAndAuthorize(fieldId, currentUser);
        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);
        double radiusMeters = radiusKm * 1000.0;

        List<OutbreakRowProjection> rows = diagnosisRepository.findNearbyOutbreaks(
                targetField.getLatitude().doubleValue(),
                targetField.getLongitude().doubleValue(),
                radiusMeters,
                since,
                diagnosisProperties.getAbstainConfidenceThreshold());

        // Loại bỏ chính thửa đang xét khỏi danh sách ổ dịch lân cận
        List<OutbreakRowProjection> nearbyRows = rows.stream()
                .filter(r -> !targetField.getId().equals(r.getFieldId()))
                .toList();

        List<NearbyOutbreakItem> items = nearbyRows.stream()
                .map(r -> {
                    boolean sameCoop = targetField.getCooperativeId().equals(r.getCooperativeId());
                    boolean verified = "CONFIRMED".equals(r.getReviewStatus()) || "CORRECTED".equals(r.getReviewStatus());
                    return NearbyOutbreakItem.builder()
                            .diseaseClassId(r.getDiseaseClassId())
                            .diseaseCode(r.getDiseaseCode())
                            .diseaseNameVi(r.getDiseaseNameVi())
                            .severityLevel(r.getSeverityLevel())
                            .alertLevel(r.getAlertLevel())
                            .distanceMeters(Math.round(r.getDistanceMeters()))
                            .approxLatitude(roundApprox(r.getLatitude()))
                            .approxLongitude(roundApprox(r.getLongitude()))
                            .sameCooperative(sameCoop)
                            .verifiedByAgronomist(verified)
                            .detectedAt(r.getCreatedAt())
                            .build();
                })
                .toList();

        Map<Byte, List<NearbyOutbreakItem>> grouped = items.stream()
                .collect(Collectors.groupingBy(NearbyOutbreakItem::diseaseClassId));

        List<DiseaseOutbreakCount> byDisease = grouped.values().stream()
                .map(list -> DiseaseOutbreakCount.builder()
                        .diseaseClassId(list.get(0).diseaseClassId())
                        .diseaseCode(list.get(0).diseaseCode())
                        .diseaseNameVi(list.get(0).diseaseNameVi())
                        .caseCount(list.size())
                        .nearestDistanceMeters(list.stream().mapToDouble(NearbyOutbreakItem::distanceMeters).min().orElse(0.0))
                        .build())
                .sorted(Comparator.comparingLong(DiseaseOutbreakCount::caseCount).reversed()
                        .thenComparingDouble(DiseaseOutbreakCount::nearestDistanceMeters))
                .toList();

        boolean hasCloseRed = items.stream()
                .anyMatch(i -> "RED".equals(i.alertLevel()) && i.distanceMeters() <= 2000.0);
        AlertLevel areaRisk;
        String advisory;
        if (items.size() >= 3 || hasCloseRed) {
            areaRisk = AlertLevel.RED;
            advisory = "Phát hiện nguy cơ ổ dịch cao trong bán kính " + radiusKm + " km (" + items.size()
                    + " ca). Khuyến nghị thăm đồng ngay và phối hợp cán bộ kỹ thuật HTX.";
        } else if (!items.isEmpty()) {
            areaRisk = AlertLevel.YELLOW;
            advisory = "Ghi nhận " + items.size() + " ca sâu bệnh trong bán kính " + radiusKm
                    + " km xung quanh (đã ẩn danh chủ ruộng). Nên tăng cường theo dõi đầu gió.";
        } else {
            areaRisk = AlertLevel.GREEN;
            advisory = "Chưa ghi nhận ổ dịch xác thực trong bán kính " + radiusKm
                    + " km trong " + days + " ngày qua.";
        }

        return NearbyOutbreakResponse.builder()
                .fieldId(fieldId)
                .radiusKm(radiusKm)
                .days(days)
                .totalCases(items.size())
                .areaRiskLevel(areaRisk)
                .advisoryMessage(advisory)
                .byDisease(byDisease)
                .cases(items)
                .build();
    }

    @Transactional(readOnly = true)
    public List<HeatmapPoint> getHeatmap(
            Long requestedCoopId,
            Byte diseaseClassId,
            int days,
            CustomUserDetails currentUser) {
        if (days < 1 || days > 90) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Khoảng thời gian bản đồ phải từ 1 đến 90 ngày");
        }
        Long coopFilter;
        if (SecurityUtils.isCoopAdmin(currentUser)) {
            if (requestedCoopId != null && !requestedCoopId.equals(currentUser.getCooperativeId())) {
                throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
            }
            coopFilter = currentUser.getCooperativeId();
        } else {
            coopFilter = requestedCoopId;
        }

        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);
        return diagnosisRepository.findHeatmapPoints(
                        coopFilter, diseaseClassId, since, diagnosisProperties.getAbstainConfidenceThreshold())
                .stream()
                .map(r -> HeatmapPoint.builder()
                        .diagnosisId(r.getDiagnosisId())
                        .cooperativeId(r.getCooperativeId())
                        .diseaseClassId(r.getDiseaseClassId())
                        .diseaseCode(r.getDiseaseCode())
                        .diseaseNameVi(r.getDiseaseNameVi())
                        .severityLevel(r.getSeverityLevel())
                        .alertLevel(r.getAlertLevel())
                        .latitude(r.getLatitude())
                        .longitude(r.getLongitude())
                        .detectedAt(r.getCreatedAt())
                        .build())
                .toList();
    }

    private BigDecimal roundApprox(BigDecimal coord) {
        return coord != null ? coord.setScale(3, RoundingMode.HALF_UP) : null;
    }
}
