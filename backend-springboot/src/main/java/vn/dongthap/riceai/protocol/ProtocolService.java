package vn.dongthap.riceai.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.protocol.ProtocolDtos.*;
import vn.dongthap.riceai.security.CustomUserDetails;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProtocolService {

    private final DiseaseClassRepository diseaseClassRepository;
    private final TreatmentProtocolRepository protocolRepository;
    private final ProtocolAuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<DiseaseClassResponse> listDiseases() {
        return diseaseClassRepository.findAllByOrderByIdAsc().stream()
                .map(DiseaseClassResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProtocolResponse> listProtocols(Byte diseaseClassId, SeverityLevel severityLevel, Boolean isActive) {
        List<TreatmentProtocol> list = protocolRepository.search(diseaseClassId, severityLevel, isActive);
        Map<Byte, DiseaseClass> diseaseMap = diseaseClassRepository.findAll().stream()
                .collect(Collectors.toMap(DiseaseClass::getId, Function.identity()));
        return list.stream()
                .map(p -> ProtocolResponse.from(p, diseaseMap.get(p.getDiseaseClassId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProtocolResponse getById(Long id) {
        TreatmentProtocol protocol = findEntity(id);
        DiseaseClass dc = diseaseClassRepository.findById(protocol.getDiseaseClassId()).orElse(null);
        return ProtocolResponse.from(protocol, dc);
    }

    @Transactional
    public ProtocolResponse create(CreateProtocolRequest req, CustomUserDetails currentUser) {
        DiseaseClass dc = diseaseClassRepository.findById(req.diseaseClassId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy loại bệnh với ID: " + req.diseaseClassId()));

        if (protocolRepository.existsByDiseaseClassIdAndSeverityLevel(req.diseaseClassId(), req.severityLevel())) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE,
                    "Phác đồ cho bệnh '" + dc.getNameVi() + "' mức độ " + req.severityLevel() + " đã tồn tại");
        }

        TreatmentProtocol protocol = TreatmentProtocol.builder()
                .diseaseClassId(dc.getId())
                .severityLevel(req.severityLevel())
                .summary(req.summary().trim())
                .recommendedActions(req.recommendedActions().trim())
                .fourRightsGuidance(req.fourRightsGuidance().trim())
                .disclaimer(req.disclaimer().trim())
                .referenceSource(req.referenceSource())
                .version(1)
                .isActive(true)
                .updatedBy(currentUser.getId())
                .build();

        TreatmentProtocol saved = protocolRepository.save(protocol);
        writeAuditLog(saved.getId(), AuditAction.CREATE, currentUser.getId(),
                null, toSnapshotJson(saved), req.changeReason().trim());

        return ProtocolResponse.from(saved, dc);
    }

    @Transactional
    public ProtocolResponse update(Long id, UpdateProtocolRequest req, CustomUserDetails currentUser) {
        TreatmentProtocol protocol = findEntity(id);
        String oldJson = toSnapshotJson(protocol);

        protocol.setSummary(req.summary().trim());
        protocol.setRecommendedActions(req.recommendedActions().trim());
        protocol.setFourRightsGuidance(req.fourRightsGuidance().trim());
        protocol.setDisclaimer(req.disclaimer().trim());
        protocol.setReferenceSource(req.referenceSource());
        protocol.setVersion(protocol.getVersion() + 1);
        protocol.setUpdatedBy(currentUser.getId());

        TreatmentProtocol saved = protocolRepository.save(protocol);
        writeAuditLog(saved.getId(), AuditAction.UPDATE, currentUser.getId(),
                oldJson, toSnapshotJson(saved), req.changeReason().trim());

        DiseaseClass dc = diseaseClassRepository.findById(saved.getDiseaseClassId()).orElse(null);
        return ProtocolResponse.from(saved, dc);
    }

    @Transactional
    public ProtocolResponse deactivate(Long id, DeactivateProtocolRequest req, CustomUserDetails currentUser) {
        TreatmentProtocol protocol = findEntity(id);
        String oldJson = toSnapshotJson(protocol);

        protocol.setIsActive(false);
        protocol.setVersion(protocol.getVersion() + 1);
        protocol.setUpdatedBy(currentUser.getId());

        TreatmentProtocol saved = protocolRepository.save(protocol);
        writeAuditLog(saved.getId(), AuditAction.DEACTIVATE, currentUser.getId(),
                oldJson, toSnapshotJson(saved), req.changeReason().trim());

        DiseaseClass dc = diseaseClassRepository.findById(saved.getDiseaseClassId()).orElse(null);
        return ProtocolResponse.from(saved, dc);
    }

    @Transactional(readOnly = true)
    public List<ProtocolAuditLogResponse> getAuditLogs(Long protocolId) {
        findEntity(protocolId);
        return auditLogRepository.findByProtocolIdOrderByCreatedAtDescIdDesc(protocolId).stream()
                .map(ProtocolAuditLogResponse::from)
                .toList();
    }

    private TreatmentProtocol findEntity(Long id) {
        return protocolRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy phác đồ với ID: " + id));
    }

    private void writeAuditLog(Long protocolId, AuditAction action, Long changedBy,
                               String oldJson, String newJson, String reason) {
        ProtocolAuditLog log = ProtocolAuditLog.builder()
                .protocolId(protocolId)
                .action(action)
                .changedBy(changedBy)
                .oldValueJson(oldJson)
                .newValueJson(newJson)
                .changeReason(reason)
                .build();
        auditLogRepository.save(log);
    }

    private String toSnapshotJson(TreatmentProtocol p) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", p.getId());
        snapshot.put("disease_class_id", p.getDiseaseClassId());
        snapshot.put("severity_level", p.getSeverityLevel().name());
        snapshot.put("summary", p.getSummary());
        snapshot.put("recommended_actions", p.getRecommendedActions());
        snapshot.put("four_rights_guidance", p.getFourRightsGuidance());
        snapshot.put("disclaimer", p.getDisclaimer());
        snapshot.put("reference_source", p.getReferenceSource());
        snapshot.put("version", p.getVersion());
        snapshot.put("is_active", p.getIsActive());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không thể serialize snapshot phác đồ sang JSON", e);
        }
    }
}
