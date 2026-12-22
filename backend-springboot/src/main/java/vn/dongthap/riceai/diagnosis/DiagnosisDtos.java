package vn.dongthap.riceai.diagnosis;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import vn.dongthap.riceai.protocol.ProtocolDtos.ProtocolResponse;
import vn.dongthap.riceai.protocol.SeverityLevel;

import java.math.BigDecimal;
import java.time.Instant;

public final class DiagnosisDtos {

    private DiagnosisDtos() {
    }

    public record ReviewDiagnosisRequest(
            @NotNull(message = "Phải chọn trạng thái rà soát (CONFIRMED hoặc CORRECTED)")
            ReviewStatus reviewStatus,
            Byte correctedClassId,
            SeverityLevel correctedSeverityLevel,
            @NotBlank(message = "Vui lòng nhập ghi chú xác nhận/hiệu chỉnh")
            @Size(max = 500)
            String reviewNote
    ) {}

    public record SimulateResultRequest(
            Long diagnosisId,
            String jobId,
            String status,
            Boolean gatekeeperPassed,
            String gatekeeperReason,
            String predictedClassCode,
            BigDecimal rawConfidence,
            BigDecimal calibratedConfidence,
            BigDecimal lesionPercent,
            SeverityLevel severityLevel,
            AlertLevel alertLevel,
            String gradcamKey,
            String modelVersion,
            Integer latencyMs,
            Boolean forcePoisonMessage
    ) {}

    @Builder
    public record DiagnosisResponse(
            Long id,
            String jobId,
            Long fieldId,
            Long fieldCropId,
            Long cooperativeId,
            Long submittedBy,
            SourceMode sourceMode,
            String imageKey,
            String imageUrl,
            String gradcamKey,
            String gradcamUrl,
            Boolean gatekeeperPassed,
            Byte predictedClassId,
            String predictedClassCode,
            String predictedClassVi,
            BigDecimal rawConfidence,
            BigDecimal calibratedConfidence,
            BigDecimal lesionPercent,
            SeverityLevel severityLevel,
            AlertLevel alertLevel,
            boolean abstained,
            String advisoryNotice,
            Long protocolId,
            ProtocolResponse protocol,
            DiagnosisStatus status,
            ReviewStatus reviewStatus,
            Long reviewedBy,
            String reviewNote,
            String modelVersion,
            Integer latencyMs,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
