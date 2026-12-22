package vn.dongthap.riceai.weather;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.weather.WeatherDtos.DailyWeatherData;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class OpenMeteoClient {

    private final RestClient restClient;
    private final String baseUrl;

    public OpenMeteoClient(@Value("${app.weather.open-meteo-url:https://api.open-meteo.com/v1/forecast}") String baseUrl) {
        this.restClient = RestClient.create();
        this.baseUrl = baseUrl;
    }

    public List<DailyWeatherData> fetchDailyWeather(double latitude, double longitude, int pastDays) {
        int safePastDays = Math.min(Math.max(pastDays, 1), 30);
        String url = baseUrl
                + "?latitude=" + latitude
                + "&longitude=" + longitude
                + "&daily=temperature_2m_min,temperature_2m_max,temperature_2m_mean,"
                + "relative_humidity_2m_mean,dew_point_2m_mean,precipitation_sum,shortwave_radiation_sum"
                + "&timezone=Asia/Ho_Chi_Minh"
                + "&past_days=" + safePastDays
                + "&forecast_days=1";
        try {
            JsonNode root = restClient.get()
                    .uri(url)
                    .retrieve()
                    .body(JsonNode.class);
            if (root == null || !root.has("daily")) {
                throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                        "Phản hồi Open-Meteo không chứa dữ liệu khí tượng ngày");
            }
            JsonNode daily = root.get("daily");
            JsonNode times = daily.get("time");
            List<DailyWeatherData> result = new ArrayList<>();
            if (times == null || !times.isArray()) {
                return result;
            }
            for (int i = 0; i < times.size(); i++) {
                result.add(DailyWeatherData.builder()
                        .logDate(LocalDate.parse(times.get(i).asText()))
                        .tempMinC(readDecimal(daily, "temperature_2m_min", i))
                        .tempMaxC(readDecimal(daily, "temperature_2m_max", i))
                        .tempMeanC(readDecimal(daily, "temperature_2m_mean", i))
                        .humidityMeanPct(readDecimal(daily, "relative_humidity_2m_mean", i))
                        .dewPointC(readDecimal(daily, "dew_point_2m_mean", i))
                        .rainfallMm(readDecimal(daily, "precipitation_sum", i))
                        .solarRadiationMj(readDecimal(daily, "shortwave_radiation_sum", i))
                        .build());
            }
            return result;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Open-Meteo API call failed for lat={}, lng={}: {}", latitude, longitude, ex.getMessage());
            throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                    "Không thể lấy dữ liệu thời tiết từ Open-Meteo: " + ex.getMessage());
        }
    }

    private BigDecimal readDecimal(JsonNode parent, String field, int idx) {
        JsonNode arr = parent.get(field);
        if (arr == null || !arr.isArray() || idx >= arr.size() || arr.get(idx).isNull()) {
            return null;
        }
        return BigDecimal.valueOf(arr.get(idx).asDouble()).setScale(2, RoundingMode.HALF_UP);
    }
}
