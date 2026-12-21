package vn.dongthap.riceai.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.user.Role;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static CustomUserDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CustomUserDetails details)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return details;
    }

    public static boolean isSystemAdmin(CustomUserDetails user) {
        return user.getRole() == Role.SYSTEM_ADMIN;
    }

    public static boolean isCoopAdmin(CustomUserDetails user) {
        return user.getRole() == Role.COOP_ADMIN;
    }

    public static boolean isFarmer(CustomUserDetails user) {
        return user.getRole() == Role.FARMER;
    }
}
