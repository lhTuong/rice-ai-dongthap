package vn.dongthap.riceai.protocol;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.time.Instant;

public final class ProtocolDtos {

    private ProtocolDtos() {
    }

    public record DiseaseClassResponse(
            Byte id,
            String code,
            String nameVi,
            PathogenType pathogenType,
            boolean supportsSegmentation,
            String description
    ) {
        public static DiseaseClassResponse from(DiseaseClass d) {
            return new DiseaseClassResponse(
                    d.getId(), d.getCode(), d.getNameVi(),
                    d.getPathogenType(), Boolean.TRUE.equals(d.getSupportsSegmentation()), d.getDescription());
        }
    }

    public record CreateProtocolRequest(
            @NotNull Byte diseaseClassId,
            @NotNull SeverityLevel severityLevel,
            @NotBlank @Size(max = 300) String summary,
            @NotBlank String recommendedActions,
            @NotBlank String fourRightsGuidance,
            @NotBlank String disclaimer,
            @Size(max = 255) String referenceSource,
            @NotBlank(message = "Bắt buộc nhập lý do tạo phác đồ để lưu Audit Log") @Size(max = 500) String changeReason
    ) {}

    public record UpdateProtocolRequest(
            @NotBlank @Size(max = 300) String summary,
            @NotBlank String recommendedActions,
            @NotBlank String fourRightsGuidance,
            @NotBlank String disclaimer,
            @Size(max = 255) String referenceSource,
            @NotBlank(message = "Bắt buộc nhập lý do chỉnh sửa phác đồ để lưu Audit Log") @Size(max = 500) String changeReason
    ) {}

    public record DeactivateProtocolRequest(
            @NotBlank(message = "Bắt buộc nhập lý do vô hiệu hóa phác đồ để lưu Audit Log") @Size(max = 500) String changeReason
    ) {}

    @Builder
    public record ProtocolResponse(
            Long id,
            Byte diseaseClassId,
            String diseaseCode,
            String diseaseNameVi,
            SeverityLevel severityLevel,
            String summary,
            String recommendedActions,
            String fourRightsGuidance,
            String disclaimer,
            String referenceSource,
            Integer version,
            boolean isActive,
            Long updatedBy,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static ProtocolResponse from(TreatmentProtocol p, DiseaseClass dc) {
            return ProtocolResponse.builder()
                    .id(p.getId())
                    .diseaseClassId(p.getDiseaseClassId())
                    .diseaseCode(dc != null ? dc.getCode() : null)
                    .diseaseNameVi(dc != null ? dc.getNameVi() : null)
                    .severityLevel(p.getSeverityLevel())
                    .summary(p.getSummary())
                    .recommendedActions(p.getRecommendedActions())
                    .fourRightsGuidance(p.getFourRightsGuidance())
                    .disclaimer(p.getDisclaimer())
                    .referenceSource(p.getReferenceSource())
                    .version(p.getVersion())
                    .isActive(Boolean.TRUE.equals(p.getIsActive()))
                    .updatedBy(p.getUpdatedBy())
                    .createdAt(p.getCreatedAt())
                    .updatedAt(p.getUpdatedAt())
                    .build();
        }
    }

    @Builder
    public record ProtocolAuditLogResponse(
            Long id,
            Long protocolId,
            AuditAction action,
            Long changedBy,
            String oldValueJson,
            String newValueJson,
            String changeReason,
            Instant createdAt
    ) {
        public static ProtocolAuditLogResponse from(ProtocolAuditLog log) {
            return ProtocolAuditLogResponse.builder()
                    .id(log.getId())
                    .protocolId(log.getProtocolId())
                    .action(log.getAction())
                    .changedBy(log.getChangedBy())
                    .oldValueJson(log.getOldValueJson())
                    .newValueJson(log.getNewValueJson())
                    .changeReason(log.getChangeReason())
                    .createdAt(log.getCreatedAt())
                    .build();
        }
    }
}
