package vn.dongthap.riceai.field;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.field.FieldDtos.*;
import vn.dongthap.riceai.security.SecurityUtils;

@RestController
@RequestMapping("/api/v1/fields")
@RequiredArgsConstructor
@Tag(name = "4. Fields (Thửa ruộng đa HTX)", description = "Quản lý thửa ruộng cô lập theo HTX, hỗ trợ đủ 3 chế độ tạo (COOP_CREATED, ONE_TAP_GPS, ADMIN_BOUNDARY)")
public class FieldController {

    private final FieldService fieldService;

    @GetMapping
    @Operation(summary = "Danh sách thửa ruộng theo quyền (FARMER: của mình đa HTX; COOP_ADMIN: cứng HTX mình; SYSTEM_ADMIN: toàn tỉnh)")
    public ApiResponse<PageResponse<FieldResponse>> list(
            @RequestParam(required = false) Long cooperativeId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(fieldService.list(
                SecurityUtils.currentUser(), cooperativeId, search, PageRequest.of(page, safeSize)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết một thửa ruộng (kiểm tra cô lập đa HTX)")
    public ApiResponse<FieldResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(fieldService.getById(id, SecurityUtils.currentUser()));
    }

    @PostMapping
    @Operation(summary = "Tạo thửa ruộng mới (3 chế độ: COOP_CREATED, ONE_TAP_GPS, ADMIN_BOUNDARY)")
    public ResponseEntity<ApiResponse<FieldResponse>> create(@Valid @RequestBody CreateFieldRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Tạo thửa ruộng thành công",
                        fieldService.create(request, SecurityUtils.currentUser())));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật thông tin thửa ruộng")
    public ApiResponse<FieldResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateFieldRequest request) {
        return ApiResponse.ok("Cập nhật thửa ruộng thành công",
                fieldService.update(id, request, SecurityUtils.currentUser()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa thửa ruộng")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        fieldService.delete(id, SecurityUtils.currentUser());
        return ApiResponse.ok("Xóa thửa ruộng thành công", null);
    }
}
