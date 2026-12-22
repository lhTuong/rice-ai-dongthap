package vn.dongthap.riceai.diagnosis;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

import java.math.BigDecimal;

/**
 * Hợp đồng JSON snake_case khóa cứng với FastAPI AI Worker theo docs/architecture/AI_JSON_CONTRACT.md.
 */
public final class DiagnosisMessageDtos {

    private DiagnosisMessageDtos() {
    }

    @Builder
    public record DiagnosisRequestMessage(
            @JsonProperty("job_id") String jobId,
            @JsonProperty("diagnosis_id") Long diagnosisId,
            @JsonProperty("field_id") Long fieldId,
            @JsonProperty("field_crop_id") Long fieldCropId,
            @JsonProperty("cooperative_id") Long cooperativeId,
            @JsonProperty("image_bucket") String imageBucket,
            @JsonProperty("image_key") String imageKey,
            @JsonProperty("sowing_date") String sowingDate,
            @JsonProperty("nss_days") Long nssDays,
            @JsonProperty("requested_at") String requestedAt
    ) {}

    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DiagnosisResultMessage(
            @JsonProperty("job_id") String jobId,
            @JsonProperty("diagnosis_id") Long diagnosisId,
            @JsonProperty("status") String status,
            @JsonProperty("gatekeeper_passed") Boolean gatekeeperPassed,
            @JsonProperty("gatekeeper_reason") String gatekeeperReason,
            @JsonProperty("predicted_class_code") String predictedClassCode,
            @JsonProperty("predicted_class_vi") String predictedClassVi,
            @JsonProperty("raw_confidence") BigDecimal rawConfidence,
            @JsonProperty("calibrated_confidence") BigDecimal calibratedConfidence,
            @JsonProperty("lesion_percent") BigDecimal lesionPercent,
            @JsonProperty("severity_level") String severityLevel,
            @JsonProperty("alert_level") String alertLevel,
            @JsonProperty("gradcam_bucket") String gradcamBucket,
            @JsonProperty("gradcam_key") String gradcamKey,
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("temperature_used") BigDecimal temperatureUsed,
            @JsonProperty("latency_ms") Integer latencyMs,
            @JsonProperty("processed_at") String processedAt
    ) {}
}
