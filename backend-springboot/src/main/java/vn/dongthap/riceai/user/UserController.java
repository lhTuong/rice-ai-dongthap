package vn.dongthap.riceai.user;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.user.UserDtos.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "3. Users & RBAC", description = "Quản lý tài khoản COOP_ADMIN (SYSTEM_ADMIN) và danh sách hộ nông dân cô lập theo HTX")
public class UserController {

    private final UserService userService;

    @PostMapping("/coop-admins")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Tạo tài khoản quản trị viên Hợp tác xã (COOP_ADMIN)")
    public ResponseEntity<ApiResponse<UserResponse>> createCoopAdmin(
            @Valid @RequestBody CreateCoopAdminRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Tạo tài khoản COOP_ADMIN thành công",
                        userService.createCoopAdmin(request)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SYSTEM_ADMIN', 'COOP_ADMIN')")
    @Operation(summary = "Danh sách người dùng (SYSTEM_ADMIN: toàn tỉnh; COOP_ADMIN: chỉ nông dân trong HTX mình)")
    public ApiResponse<PageResponse<UserResponse>> listUsers(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Long cooperativeId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(userService.listUsers(
                SecurityUtils.currentUser(), role, cooperativeId, search, PageRequest.of(page, safeSize)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Khóa / mở khóa tài khoản (khi khóa tự động thu hồi phiên Redis)")
    public ApiResponse<UserResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        return ApiResponse.ok("Cập nhật trạng thái tài khoản thành công",
                userService.updateStatus(id, request.isActive()));
    }

    @PutMapping("/me/fcm-token")
    @Operation(summary = "Đăng ký / cập nhật FCM device token để nhận Push Notification")
    public ApiResponse<Void> updateFcmToken(@Valid @RequestBody UpdateFcmTokenRequest request) {
        userService.updateFcmToken(SecurityUtils.currentUser().getId(), request.fcmToken());
        return ApiResponse.ok("Cập nhật FCM token thành công", null);
    }
}
