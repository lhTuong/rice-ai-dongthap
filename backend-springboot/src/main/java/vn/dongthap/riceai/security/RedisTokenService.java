package vn.dongthap.riceai.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;

/**
 * Lưu trữ Refresh Token Rotation & Access Token Blacklist trên Redis.
 * Key patterns:
 * - auth:blacklist:{jti}          -> "1" (TTL = thời gian sống còn lại của Access Token)
 * - auth:refresh:{userId}:{jti}   -> SHA-256 hash của Refresh Token (TTL = 7 ngày)
 * - auth:user_tokens:{userId}     -> Set các jti Refresh Token đang hoạt động của user
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisTokenService {

    private static final String BLACKLIST_PREFIX = "auth:blacklist:";
    private static final String REFRESH_PREFIX = "auth:refresh:";
    private static final String USER_TOKENS_PREFIX = "auth:user_tokens:";

    private final StringRedisTemplate redisTemplate;

    public void storeRefreshToken(Long userId, String jti, String rawRefreshToken, long ttlMillis) {
        if (ttlMillis <= 0) {
            return;
        }
        String key = refreshKey(userId, jti);
        String userSetKey = userTokensKey(userId);
        Duration ttl = Duration.ofMillis(ttlMillis);
        redisTemplate.opsForValue().set(key, sha256(rawRefreshToken), ttl);
        redisTemplate.opsForSet().add(userSetKey, jti);
        redisTemplate.expire(userSetKey, ttl);
    }

    /**
     * Xác thực Refresh Token tồn tại và khớp hash trên Redis.
     * Nếu hợp lệ sẽ xóa token cũ ngay lập tức (rotation).
     * Nếu không tồn tại hoặc không khớp (nghi ngờ tái sử dụng token cũ) sẽ thu hồi toàn bộ phiên của user.
     */
    public boolean consumeRefreshToken(Long userId, String jti, String rawRefreshToken) {
        String key = refreshKey(userId, jti);
        String storedHash = redisTemplate.opsForValue().get(key);
        if (storedHash == null || !storedHash.equals(sha256(rawRefreshToken))) {
            log.warn("Phát hiện Refresh Token không hợp lệ hoặc bị tái sử dụng cho userId={}, thu hồi toàn bộ phiên!", userId);
            revokeAllUserRefreshTokens(userId);
            return false;
        }
        redisTemplate.delete(key);
        redisTemplate.opsForSet().remove(userTokensKey(userId), jti);
        return true;
    }

    public void blacklistAccessToken(String jti, long remainingTtlMillis) {
        if (jti == null || remainingTtlMillis <= 0) {
            return;
        }
        redisTemplate.opsForValue().set(BLACKLIST_PREFIX + jti, "1", Duration.ofMillis(remainingTtlMillis));
    }

    public boolean isAccessTokenBlacklisted(String jti) {
        if (jti == null) {
            return false;
        }
        return Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_PREFIX + jti));
    }

    public void revokeRefreshToken(Long userId, String jti) {
        redisTemplate.delete(refreshKey(userId, jti));
        redisTemplate.opsForSet().remove(userTokensKey(userId), jti);
    }

    public void revokeAllUserRefreshTokens(Long userId) {
        String userSetKey = userTokensKey(userId);
        Set<String> jtis = redisTemplate.opsForSet().members(userSetKey);
        if (jtis != null && !jtis.isEmpty()) {
            for (String jti : jtis) {
                redisTemplate.delete(refreshKey(userId, jti));
            }
        }
        redisTemplate.delete(userSetKey);
    }

    private String refreshKey(Long userId, String jti) {
        return REFRESH_PREFIX + userId + ":" + jti;
    }

    private String userTokensKey(Long userId) {
        return USER_TOKENS_PREFIX + userId;
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
