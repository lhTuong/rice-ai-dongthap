package vn.dongthap.riceai.weather;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class WeatherDtos {

    private WeatherDtos() {
    }

    @Builder
    public record DailyWeatherData(
            LocalDate logDate,
            BigDecimal tempMinC,
            BigDecimal tempMaxC,
            BigDecimal tempMeanC,
            BigDecimal humidityMeanPct,
            BigDecimal dewPointC,
            BigDecimal rainfallMm,
            BigDecimal solarRadiationMj
    ) {}

    @Builder
    public record WeatherSyncResponse(
            int fieldsSynced,
            int openMeteoCallsMade,
            int recordsUpserted,
            Instant syncedAt
    ) {}

    /**
     * Khối tổng hợp 7 ngày khớp 100% đầu vào POST /api/v1/forecast của AI_JSON_CONTRACT.md.
     */
    @Builder
    public record Weather7dSummary(
            BigDecimal tempMinAvgC,
            BigDecimal tempMaxAvgC,
            BigDecimal humidityMeanPct,
            int daysHumidityGt90,
            BigDecimal dewPointAvgC,
            BigDecimal rainfallSumMm,
            BigDecimal solarRadiationAvgMj
    ) {}

    @Builder
    public record FieldWeatherResponse(
            Long fieldId,
            int daysRequested,
            Weather7dSummary weather7d,
            List<DailyWeatherData> dailyLogs
    ) {}
}
