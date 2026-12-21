package vn.dongthap.riceai.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import vn.dongthap.riceai.cooperative.CooperativeSummaryDto;
import vn.dongthap.riceai.user.Role;

import java.util.List;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Số điện thoại không được để trống")
            @Pattern(regexp = "^0\\d{9,10}$", message = "Số điện thoại không hợp lệ (bắt đầu bằng 0, 10-11 chữ số)")
            String phone,

            @NotBlank(message = "Mật khẩu không được để trống")
            @Size(min = 6, max = 72, message = "Mật khẩu từ 6 đến 72 ký tự")
            String password,

            @NotBlank(message = "Họ tên không được để trống")
            @Size(max = 150)
            String fullName,

            @Email(message = "Email không hợp lệ")
            @Size(max = 150)
            String email
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Số điện thoại không được để trống")
            String phone,

            @NotBlank(message = "Mật khẩu không được để trống")
            String password
    ) {}

    public record RefreshRequest(
            @NotBlank(message = "Refresh token không được để trống")
            String refreshToken
    ) {}

    public record LogoutRequest(
            String refreshToken
    ) {}

    @Builder
    public record UserProfileResponse(
            Long id,
            String phone,
            String fullName,
            String email,
            Role role,
            Long cooperativeId,
            boolean isActive,
            List<CooperativeSummaryDto> cooperatives
    ) {}

    @Builder
    public record AuthResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInSeconds,
            int autoClaimedFieldsCount,
            UserProfileResponse user
    ) {}
}
