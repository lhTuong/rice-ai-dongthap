package vn.dongthap.riceai.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.auth.AuthDtos.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.security.SecurityUtils;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "1. Auth & JWT", description = "Đăng ký Nông dân (kèm Auto-claim), Đăng nhập, Refresh Token Rotation, Đăng xuất Redis Blacklist")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Đăng ký tài khoản Nông dân (tự động nhận thửa ruộng đã được HTX tạo hộ theo SĐT)")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse res = authService.register(request);
        String msg = res.autoClaimedFieldsCount() > 0
                ? "Đăng ký thành công và đã tự động liên kết " + res.autoClaimedFieldsCount() + " thửa ruộng"
                : "Đăng ký tài khoản thành công";
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(msg, res));
    }

    @PostMapping("/login")
    @Operation(summary = "Đăng nhập bằng Số điện thoại + Mật khẩu")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok("Đăng nhập thành công", authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Cấp lại Access Token và xoay vòng Refresh Token trên Redis")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok("Làm mới phiên thành công", authService.refresh(request));
    }

    @PostMapping("/logout")
    @Operation(summary = "Đăng xuất (đưa Access Token vào Redis Blacklist và thu hồi Refresh Token)")
    public ApiResponse<Void> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @RequestBody(required = false) LogoutRequest request) {
        authService.logout(authHeader, SecurityUtils.currentUser(), request);
        return ApiResponse.ok("Đăng xuất thành công", null);
    }

    @GetMapping("/me")
    @Operation(summary = "Lấy thông tin hồ sơ người dùng đang đăng nhập")
    public ApiResponse<UserProfileResponse> me() {
        return ApiResponse.ok(authService.getProfile(SecurityUtils.currentUser()));
    }
}
