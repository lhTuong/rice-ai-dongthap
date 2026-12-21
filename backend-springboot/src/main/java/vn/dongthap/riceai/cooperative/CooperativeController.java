package vn.dongthap.riceai.cooperative;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.cooperative.CooperativeDtos.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/cooperatives")
@RequiredArgsConstructor
@Tag(name = "2. Cooperatives (HTX)", description = "Danh mục Hợp tác xã tỉnh Đồng Tháp (công khai tra cứu địa giới; SYSTEM_ADMIN quản trị)")
public class CooperativeController {

    private final CooperativeService cooperativeService;

    @GetMapping
    @Operation(summary = "Danh sách Hợp tác xã (hỗ trợ lọc district, commune, status)")
    public ApiResponse<List<CooperativeResponse>> list(
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String commune,
            @RequestParam(required = false) CooperativeStatus status) {
        return ApiResponse.ok(cooperativeService.list(district, commune, status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết một Hợp tác xã")
    public ApiResponse<CooperativeResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(cooperativeService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Tạo mới Hợp tác xã")
    public ResponseEntity<ApiResponse<CooperativeResponse>> create(
            @Valid @RequestBody CreateCooperativeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Tạo Hợp tác xã thành công", cooperativeService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Cập nhật thông tin Hợp tác xã")
    public ApiResponse<CooperativeResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCooperativeRequest request) {
        return ApiResponse.ok("Cập nhật Hợp tác xã thành công", cooperativeService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Kích hoạt / tạm ngưng Hợp tác xã")
    public ApiResponse<CooperativeResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStatusRequest request) {
        return ApiResponse.ok("Cập nhật trạng thái HTX thành công",
                cooperativeService.updateStatus(id, request.status()));
    }
}
