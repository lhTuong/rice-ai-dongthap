package vn.dongthap.riceai.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.dongthap.riceai.auth.AuthDtos.*;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.cooperative.CooperativeRepository;
import vn.dongthap.riceai.cooperative.CooperativeSummaryDto;
import vn.dongthap.riceai.field.FieldRepository;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.JwtService;
import vn.dongthap.riceai.security.RedisTokenService;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.user.UserRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final FieldRepository fieldRepository;
    private final CooperativeRepository cooperativeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RedisTokenService redisTokenService;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String phone = req.phone().trim();
        if (userRepository.existsByPhone(phone)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Số điện thoại đã được đăng ký");
        }
        String email = StringUtils.hasText(req.email()) ? req.email().trim().toLowerCase() : null;
        if (email != null && userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Email đã được sử dụng");
        }

        User farmer = User.builder()
                .phone(phone)
                .passwordHash(passwordEncoder.encode(req.password()))
                .fullName(req.fullName().trim())
                .email(email)
                .role(Role.FARMER)
                .cooperativeId(null)
                .isActive(true)
                .build();

        User saved = userRepository.save(farmer);

        // Auto-claim các thửa ruộng đã được HTX tạo hộ theo SĐT
        int claimedCount = fieldRepository.claimFieldsByOwnerPhone(phone, saved.getId());

        return issueAuthTokens(saved, claimedCount);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByPhone(req.phone().trim())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }
        return issueAuthTokens(user, 0);
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(RefreshRequest req) {
        Claims claims;
        try {
            claims = jwtService.parseClaims(req.refreshToken().trim());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        if (!JwtService.TYPE_REFRESH.equals(claims.get(JwtService.CLAIM_TYPE, String.class))) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        Long userId = claims.get(JwtService.CLAIM_USER_ID, Long.class);
        String jti = claims.getId();
        if (userId == null || !StringUtils.hasText(jti)) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        boolean validAndRotated = redisTokenService.consumeRefreshToken(userId, jti, req.refreshToken().trim());
        if (!validAndRotated) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN,
                    "Refresh token đã hết hạn hoặc bị tái sử dụng. Vui lòng đăng nhập lại.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            redisTokenService.revokeAllUserRefreshTokens(userId);
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }

        return issueAuthTokens(user, 0);
    }

    public void logout(String bearerHeader, CustomUserDetails currentUser, LogoutRequest req) {
        if (StringUtils.hasText(bearerHeader) && bearerHeader.startsWith("Bearer ")) {
            String accessToken = bearerHeader.substring(7).trim();
            try {
                Claims claims = jwtService.parseClaims(accessToken);
                redisTokenService.blacklistAccessToken(claims.getId(), jwtService.getRemainingTtlMillis(claims));
            } catch (JwtException | IllegalArgumentException ignored) {
            }
        }

        if (req != null && StringUtils.hasText(req.refreshToken())) {
            try {
                Claims rClaims = jwtService.parseClaims(req.refreshToken().trim());
                Long rUserId = rClaims.get(JwtService.CLAIM_USER_ID, Long.class);
                if (rUserId != null && rUserId.equals(currentUser.getId())) {
                    redisTokenService.revokeRefreshToken(rUserId, rClaims.getId());
                }
            } catch (JwtException | IllegalArgumentException ignored) {
            }
        } else {
            redisTokenService.revokeAllUserRefreshTokens(currentUser.getId());
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(CustomUserDetails currentUser) {
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy người dùng"));
        return buildProfile(user);
    }

    private AuthResponse issueAuthTokens(User user, int claimedFieldsCount) {
        var access = jwtService.generateAccessToken(user);
        var refresh = jwtService.generateRefreshToken(user);
        redisTokenService.storeRefreshToken(user.getId(), refresh.jti(), refresh.token(),
                jwtService.getRefreshExpirationMillis());

        return AuthResponse.builder()
                .accessToken(access.token())
                .refreshToken(refresh.token())
                .tokenType("Bearer")
                .expiresInSeconds(jwtService.getAccessExpirationSeconds())
                .autoClaimedFieldsCount(claimedFieldsCount)
                .user(buildProfile(user))
                .build();
    }

    private UserProfileResponse buildProfile(User user) {
        List<CooperativeSummaryDto> coops;
        if (user.getRole() == Role.COOP_ADMIN && user.getCooperativeId() != null) {
            coops = cooperativeRepository.findById(user.getCooperativeId())
                    .map(c -> List.of(CooperativeSummaryDto.from(c)))
                    .orElse(List.of());
        } else if (user.getRole() == Role.FARMER) {
            coops = cooperativeRepository.findDistinctByFarmerId(user.getId()).stream()
                    .map(CooperativeSummaryDto::from)
                    .toList();
        } else {
            coops = List.of();
        }

        return UserProfileResponse.builder()
                .id(user.getId())
                .phone(user.getPhone())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .role(user.getRole())
                .cooperativeId(user.getCooperativeId())
                .isActive(Boolean.TRUE.equals(user.getIsActive()))
                .cooperatives(coops)
                .build();
    }
}
