package vn.dongthap.riceai.forecast;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.forecast.ForecastDtos.*;
import vn.dongthap.riceai.security.SecurityUtils;

import java.util.List;

@RestController
@RequestMapping("/api/v1/forecasts")
@RequiredArgsConstructor
@Tag(name = "11. Forecasts (FastAPI 3–5 ngày)", description = "Kết nối FastAPI /api/v1/forecast từ thời tiết 7 ngày + NSS + ổ dịch 5 km và lưu bảng outbreak_forecasts")
public class ForecastController {

    private final ForecastService forecastService;

    @PostMapping("/fields/{fieldId}/generate")
    @Operation(summary = "Sinh dự báo nguy cơ sâu bệnh 3–5 ngày mới cho thửa ruộng từ FastAPI AI Service")
    public ResponseEntity<ApiResponse<FieldForecastGenerateResponse>> generate(
            @PathVariable Long fieldId,
            @RequestParam(defaultValue = "5") int horizonDays) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Đã sinh dự báo nguy cơ sâu bệnh thành công",
                        forecastService.generateForField(fieldId, horizonDays, SecurityUtils.currentUser())));
    }

    @GetMapping("/fields/{fieldId}")
    @Operation(summary = "Lịch sử dự báo nguy cơ sâu bệnh của thửa ruộng")
    public ApiResponse<List<ForecastItemResponse>> listByField(@PathVariable Long fieldId) {
        return ApiResponse.ok(forecastService.listByField(fieldId, SecurityUtils.currentUser()));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('COOP_ADMIN', 'SYSTEM_ADMIN')")
    @Operation(summary = "[COOP_ADMIN / SYSTEM_ADMIN] Tổng hợp cảnh báo dự báo theo HTX (hoặc toàn tỉnh)")
    public ApiResponse<ForecastSummaryResponse> summary(
            @RequestParam(required = false) Long cooperativeId,
            @RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(forecastService.getSummary(cooperativeId, days, SecurityUtils.currentUser()));
    }
}
