package vn.dongthap.riceai.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.dongthap.riceai.auth.AuthDtos.*;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.cooperative.CooperativeRepository;
import vn.dongthap.riceai.field.FieldRepository;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.JwtProperties;
import vn.dongthap.riceai.security.JwtService;
import vn.dongthap.riceai.security.RedisTokenService;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.user.UserRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthAndRedisTokenTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private FieldRepository fieldRepository;
    @Mock
    private CooperativeRepository cooperativeRepository;
    @Mock
    private RedisTokenService redisTokenService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(10);
        JwtProperties props = new JwtProperties();
        props.setSecret("UnitTestSuperSecretKeyForHS256JwtSigningAtLeast64BytesLongEnough!");
        props.setAccessExpirationMs(1800000L);
        props.setRefreshExpirationMs(604800000L);
        jwtService = new JwtService(props);
        authService = new AuthService(
                userRepository, fieldRepository, cooperativeRepository,
                passwordEncoder, jwtService, redisTokenService);
    }

    @Test
    void registerFarmer_autoClaimsPendingFieldsAndStoresRefreshToken() {
        when(userRepository.existsByPhone("0933333333")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
        when(fieldRepository.claimFieldsByOwnerPhone("0933333333", 99L)).thenReturn(2);
        when(cooperativeRepository.findDistinctByFarmerId(99L)).thenReturn(List.of());

        AuthResponse res = authService.register(new RegisterRequest(
                "0933333333", "Password@123", "Nguyễn Văn Nông Dân", null));

        assertThat(res.autoClaimedFieldsCount()).isEqualTo(2);
        assertThat(res.user().role()).isEqualTo(Role.FARMER);
        assertThat(res.accessToken()).isNotBlank();
        assertThat(res.refreshToken()).isNotBlank();
        verify(fieldRepository).claimFieldsByOwnerPhone("0933333333", 99L);
        verify(redisTokenService).storeRefreshToken(eq(99L), anyString(), eq(res.refreshToken()), anyLong());
    }

    @Test
    void refresh_rotatesValidTokenAndRejectsReusedToken() {
        User farmer = User.builder()
                .id(4L).phone("0911111111").passwordHash(passwordEncoder.encode("Password@123"))
                .fullName("Lê Minh Tuấn").role(Role.FARMER).isActive(true).build();
        var oldRefresh = jwtService.generateRefreshToken(farmer);

        when(redisTokenService.consumeRefreshToken(4L, oldRefresh.jti(), oldRefresh.token())).thenReturn(true);
        when(userRepository.findById(4L)).thenReturn(Optional.of(farmer));
        when(cooperativeRepository.findDistinctByFarmerId(4L)).thenReturn(List.of());

        AuthResponse rotated = authService.refresh(new RefreshRequest(oldRefresh.token()));
        assertThat(rotated.accessToken()).isNotBlank();
        assertThat(rotated.refreshToken()).isNotEqualTo(oldRefresh.token());
        verify(redisTokenService).storeRefreshToken(eq(4L), anyString(), eq(rotated.refreshToken()), anyLong());

        // Simulate reuse of old refresh token
        when(redisTokenService.consumeRefreshToken(4L, oldRefresh.jti(), oldRefresh.token())).thenReturn(false);
        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(oldRefresh.token())))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);
    }

    @Test
    void logout_blacklistsAccessTokenAndRevokesRefreshToken() {
        User farmer = User.builder()
                .id(4L).phone("0911111111").passwordHash("hash")
                .fullName("Lê Minh Tuấn").role(Role.FARMER).isActive(true).build();
        var access = jwtService.generateAccessToken(farmer);
        var refresh = jwtService.generateRefreshToken(farmer);
        CustomUserDetails details = new CustomUserDetails(farmer);

        authService.logout("Bearer " + access.token(), details, new LogoutRequest(refresh.token()));

        verify(redisTokenService).blacklistAccessToken(eq(access.jti()), anyLong());
        verify(redisTokenService).revokeRefreshToken(4L, refresh.jti());
    }
}
