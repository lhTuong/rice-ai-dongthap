package vn.dongthap.riceai.forecast;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import vn.dongthap.riceai.diagnosis.AlertLevel;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ForecastDtos {

    private ForecastDtos() {
    }

    // ===== AI Contract snake_case DTOs (POST /api/v1/forecast on FastAPI) =====

    @Builder
    public record AiWeather7dPayload(
            @JsonProperty("temp_min_avg_c") double tempMinAvgC,
            @JsonProperty("temp_max_avg_c") double tempMaxAvgC,
            @JsonProperty("humidity_mean_pct") double humidityMeanPct,
            @JsonProperty("days_humidity_gt_90") int daysHumidityGt90,
            @JsonProperty("dew_point_avg_c") double dewPointAvgC,
            @JsonProperty("rainfall_sum_mm") double rainfallSumMm,
            @JsonProperty("solar_radiation_avg_mj") double solarRadiationAvgMj
    ) {}

    @Builder
    public record AiForecastRequest(
            @JsonProperty("field_id") Long fieldId,
            @JsonProperty("field_crop_id") Long fieldCropId,
            @JsonProperty("cooperative_id") Long cooperativeId,
            @JsonProperty("forecast_date") String forecastDate,
            @JsonProperty("horizon_days") int horizonDays,
            @JsonProperty("nss_days") int nssDays,
            @JsonProperty("nearby_outbreaks_count") int nearbyOutbreaksCount,
            @JsonProperty("weather_7d") AiWeather7dPayload weather7d
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiDiseaseRiskItem(
            @JsonProperty("disease_class_code") String diseaseClassCode,
            @JsonProperty("disease_class_vi") String diseaseClassVi,
            @JsonProperty("risk_score") BigDecimal riskScore,
            @JsonProperty("risk_level") String riskLevel,
            @JsonProperty("advisory_text") String advisoryText
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiForecastResponse(
            @JsonProperty("field_id") Long fieldId,
            @JsonProperty("forecast_date") String forecastDate,
            @JsonProperty("horizon_days") int horizonDays,
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("risk_score") BigDecimal riskScore,
            @JsonProperty("risk_level") String riskLevel,
            @JsonProperty("top_risk_diseases") List<AiDiseaseRiskItem> topRiskDiseases
    ) {}

    // ===== Public REST camelCase DTOs =====

    @Builder
    public record ForecastItemResponse(
            Long id,
            Long fieldId,
            Long fieldCropId,
            Long cooperativeId,
            Byte diseaseClassId,
            String diseaseCode,
            String diseaseNameVi,
            LocalDate forecastDate,
            int horizonDays,
            int nssDays,
            int nearbyOutbreaksCount,
            BigDecimal riskScore,
            AlertLevel riskLevel,
            String advisoryText,
            String modelVersion,
            Instant createdAt
    ) {}

    @Builder
    public record FieldForecastGenerateResponse(
            Long fieldId,
            LocalDate forecastDate,
            int horizonDays,
            int nssDays,
            int nearbyOutbreaksCount,
            BigDecimal overallRiskScore,
            AlertLevel overallRiskLevel,
            String modelVersion,
            boolean usedDefaultWeather,
            List<ForecastItemResponse> items
    ) {}

    @Builder
    public record ForecastSummaryResponse(
            Long cooperativeId,
            int days,
            long totalRecords,
            long redCount,
            long yellowCount,
            long greenCount,
            List<ForecastItemResponse> topAlerts
    ) {}
}
