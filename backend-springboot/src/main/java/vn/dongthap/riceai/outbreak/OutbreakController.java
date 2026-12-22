package vn.dongthap.riceai.outbreak;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.outbreak.OutbreakDtos.HeatmapPoint;
import vn.dongthap.riceai.outbreak.OutbreakDtos.NearbyOutbreakResponse;
import vn.dongthap.riceai.security.SecurityUtils;

import java.util.List;

@RestController
@RequestMapping("/api/v1/outbreaks")
@RequiredArgsConstructor
@Tag(name = "8. Outbreaks (MySQL Spatial 1–5 km)", description = "Quét ổ dịch bằng ST_Distance_Sphere xuyên HTX (ẩn danh PII) & dữ liệu Heatmap dịch tễ")
public class OutbreakController {

    private final OutbreakService outbreakService;

    @GetMapping("/nearby")
    @Operation(summary = "Quét ổ dịch xung quanh thửa ruộng trong bán kính 1–5 km (xuyên HTX, ẩn danh PII)")
    public ApiResponse<NearbyOutbreakResponse> nearby(
            @RequestParam Long fieldId,
            @RequestParam(defaultValue = "5") double radiusKm,
            @RequestParam(defaultValue = "14") int days) {
        return ApiResponse.ok(outbreakService.getNearbyOutbreaks(
                fieldId, radiusKm, days, SecurityUtils.currentUser()));
    }

    @GetMapping("/heatmap")
    @PreAuthorize("hasAnyRole('COOP_ADMIN', 'SYSTEM_ADMIN')")
    @Operation(summary = "[COOP_ADMIN / SYSTEM_ADMIN] Dữ liệu điểm Heatmap dịch tễ phục vụ bản đồ React")
    public ApiResponse<List<HeatmapPoint>> heatmap(
            @RequestParam(required = false) Long cooperativeId,
            @RequestParam(required = false) Byte diseaseClassId,
            @RequestParam(defaultValue = "14") int days) {
        return ApiResponse.ok(outbreakService.getHeatmap(
                cooperativeId, diseaseClassId, days, SecurityUtils.currentUser()));
    }
}
