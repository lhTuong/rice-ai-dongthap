package vn.dongthap.riceai.user;

import jakarta.validation.constraints.*;
import lombok.Builder;

import java.time.Instant;

public final class UserDtos {

    private UserDtos() {
    }

    public record CreateCoopAdminRequest(
            @NotBlank @Pattern(regexp = "^0\\d{9,10}$", message = "Số điện thoại không hợp lệ")
            String phone,
            @NotBlank @Size(min = 6, max = 72)
            String password,
            @NotBlank @Size(max = 150)
            String fullName,
            @Email @Size(max = 150)
            String email,
            @NotNull(message = "Phải chỉ định Hợp tác xã quản lý")
            Long cooperativeId
    ) {}

    public record UpdateUserStatusRequest(
            @NotNull Boolean isActive
    ) {}

    public record UpdateFcmTokenRequest(
            @NotBlank(message = "FCM token không được để trống")
            @Size(max = 255)
            String fcmToken
    ) {}

    @Builder
    public record UserResponse(
            Long id,
            String phone,
            String fullName,
            String email,
            Role role,
            Long cooperativeId,
            boolean isActive,
            Instant createdAt
    ) {
        public static UserResponse from(User u) {
            return UserResponse.builder()
                    .id(u.getId())
                    .phone(u.getPhone())
                    .fullName(u.getFullName())
                    .email(u.getEmail())
                    .role(u.getRole())
                    .cooperativeId(u.getCooperativeId())
                    .isActive(Boolean.TRUE.equals(u.getIsActive()))
                    .createdAt(u.getCreatedAt())
                    .build();
        }
    }
}
