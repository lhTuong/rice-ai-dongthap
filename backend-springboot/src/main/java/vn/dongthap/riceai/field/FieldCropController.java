package vn.dongthap.riceai.field;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.field.FieldDtos.*;
import vn.dongthap.riceai.security.SecurityUtils;

import java.util.List;

@RestController
@RequestMapping("/api/v1/fields/{fieldId}/crops")
@RequiredArgsConstructor
@Tag(name = "5. Field Crops (Mùa vụ & NSS)", description = "Quản lý mùa vụ Đông Xuân / Hè Thu và tính tự động Số ngày sau sạ (NSS)")
public class FieldCropController {

    private final FieldCropService cropService;

    @GetMapping
    @Operation(summary = "Danh sách mùa vụ của thửa ruộng kèm chỉ số NSS tự động")
    public ApiResponse<List<FieldCropResponse>> list(@PathVariable Long fieldId) {
        return ApiResponse.ok(cropService.listByField(fieldId, SecurityUtils.currentUser()));
    }

    @PostMapping
    @Operation(summary = "Tạo mùa vụ mới (tối đa 1 vụ ACTIVE mỗi thửa)")
    public ResponseEntity<ApiResponse<FieldCropResponse>> create(
            @PathVariable Long fieldId,
            @Valid @RequestBody CreateCropRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Tạo mùa vụ thành công",
                        cropService.create(fieldId, request, SecurityUtils.currentUser())));
    }

    @PatchMapping("/{cropId}/harvest")
    @Operation(summary = "Đánh dấu mùa vụ đã thu hoạch (HARVESTED)")
    public ApiResponse<FieldCropResponse> markHarvested(
            @PathVariable Long fieldId,
            @PathVariable Long cropId,
            @RequestBody(required = false) HarvestCropRequest request) {
        return ApiResponse.ok("Cập nhật thu hoạch thành công",
                cropService.markHarvested(fieldId, cropId, request, SecurityUtils.currentUser()));
    }
}
