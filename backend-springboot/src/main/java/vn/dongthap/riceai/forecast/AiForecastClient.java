package vn.dongthap.riceai.forecast;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.forecast.ForecastDtos.AiForecastRequest;
import vn.dongthap.riceai.forecast.ForecastDtos.AiForecastResponse;

@Slf4j
@Component
public class AiForecastClient {

    private final RestClient restClient;
    private final String aiServiceUrl;

    public AiForecastClient(@Value("${app.ai-service.url:http://localhost:8000}") String aiServiceUrl) {
        this.restClient = RestClient.create();
        this.aiServiceUrl = aiServiceUrl.endsWith("/")
                ? aiServiceUrl.substring(0, aiServiceUrl.length() - 1)
                : aiServiceUrl;
    }

    public AiForecastResponse predict(AiForecastRequest request) {
        try {
            AiForecastResponse res = restClient.post()
                    .uri(aiServiceUrl + "/api/v1/forecast")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(AiForecastResponse.class);
            if (res == null) {
                throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                        "Phản hồi rỗng từ FastAPI /api/v1/forecast");
            }
            return res;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Không thể gọi FastAPI /api/v1/forecast tại {}: {}", aiServiceUrl, ex.getMessage());
            throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                    "Lỗi kết nối dịch vụ dự báo AI (FastAPI): " + ex.getMessage());
        }
    }
}
