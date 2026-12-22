package vn.dongthap.riceai.user;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.cooperative.CooperativeService;
import vn.dongthap.riceai.cooperative.CooperativeStatus;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.RedisTokenService;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.user.UserDtos.*;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final CooperativeService cooperativeService;
    private final PasswordEncoder passwordEncoder;
    private final RedisTokenService redisTokenService;

    @Transactional
    public UserResponse createCoopAdmin(CreateCoopAdminRequest req) {
        String phone = req.phone().trim();
        if (userRepository.existsByPhone(phone)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Số điện thoại đã được sử dụng");
        }
        String email = StringUtils.hasText(req.email()) ? req.email().trim().toLowerCase() : null;
        if (email != null && userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Email đã được sử dụng");
        }

        var coop = cooperativeService.findEntity(req.cooperativeId());
        if (coop.getStatus() != CooperativeStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Hợp tác xã đang tạm ngưng hoạt động");
        }

        User admin = User.builder()
                .phone(phone)
                .passwordHash(passwordEncoder.encode(req.password()))
                .fullName(req.fullName().trim())
                .email(email)
                .role(Role.COOP_ADMIN)
                .cooperativeId(coop.getId())
                .isActive(true)
                .build();

        return UserResponse.from(userRepository.save(admin));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> listUsers(
            CustomUserDetails currentUser,
            Role role,
            Long cooperativeId,
            String search,
            Pageable pageable) {
        String keyword = StringUtils.hasText(search) ? search.trim() : null;
        Page<User> page;
        if (SecurityUtils.isSystemAdmin(currentUser)) {
            page = userRepository.searchUsers(role, cooperativeId, keyword, pageable);
        } else if (SecurityUtils.isCoopAdmin(currentUser)) {
            if (currentUser.getCooperativeId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản quản trị HTX chưa được gắn Hợp tác xã");
            }
            // Cô lập nghiêm ngặt: COOP_ADMIN chỉ thấy nông dân có ruộng thuộc HTX của mình
            page = userRepository.findFarmersByCooperativeId(currentUser.getCooperativeId(), keyword, pageable);
        } else {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return PageResponse.from(page, UserResponse::from);
    }

    @Transactional
    public UserResponse updateStatus(Long userId, boolean isActive) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy người dùng"));
        user.setIsActive(isActive);
        User saved = userRepository.save(user);
        if (!isActive) {
            // Thu hồi toàn bộ Refresh Token trên Redis khi khóa tài khoản
            redisTokenService.revokeAllUserRefreshTokens(userId);
        }
        return UserResponse.from(saved);
    }

    @Transactional
    public void updateFcmToken(Long userId, String fcmToken) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy người dùng"));
        user.setFcmToken(fcmToken.trim());
        userRepository.save(user);
    }
}
