package vn.dongthap.riceai.weather;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.weather.WeatherDtos.FieldWeatherResponse;
import vn.dongthap.riceai.weather.WeatherDtos.WeatherSyncResponse;

@RestController
@RequestMapping("/api/v1/weather")
@RequiredArgsConstructor
@Tag(name = "9. Weather (Open-Meteo Sync)", description = "Đồng bộ khí tượng ngày theo từng thửa ruộng (gom lưới ~1 km) & tổng hợp weather_7d cho AI dự báo")
public class WeatherController {

    private final WeatherSyncService weatherSyncService;

    @PostMapping("/sync")
    @PreAuthorize("hasAnyRole('SYSTEM_ADMIN', 'COOP_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN / COOP_ADMIN] Kích hoạt kéo dữ liệu khí tượng thật từ Open-Meteo ngay lập tức")
    public ApiResponse<WeatherSyncResponse> sync(
            @RequestParam(required = false) Long fieldId,
            @RequestParam(required = false, defaultValue = "7") Integer pastDays) {
        return ApiResponse.ok("Đồng bộ dữ liệu thời tiết Open-Meteo thành công",
                weatherSyncService.syncWeather(fieldId, pastDays, SecurityUtils.currentUser()));
    }

    @GetMapping("/fields/{fieldId}")
    @Operation(summary = "Xem chuỗi khí tượng ngày của thửa ruộng kèm khối tổng hợp weather7d")
    public ApiResponse<FieldWeatherResponse> getFieldWeather(
            @PathVariable Long fieldId,
            @RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(weatherSyncService.getFieldWeather(fieldId, days, SecurityUtils.currentUser()));
    }
}
