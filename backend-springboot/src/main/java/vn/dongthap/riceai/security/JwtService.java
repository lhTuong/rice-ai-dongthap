package vn.dongthap.riceai.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;
import vn.dongthap.riceai.user.User;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    public static final String CLAIM_TYPE = "type";
    public static final String CLAIM_USER_ID = "userId";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_COOP_ID = "cooperativeId";
    public static final String TYPE_ACCESS = "ACCESS";
    public static final String TYPE_REFRESH = "REFRESH";

    private final JwtProperties properties;
    private final SecretKey signingKey;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        this.signingKey = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public record GeneratedToken(String token, String jti, Instant expiresAt) {}

    public GeneratedToken generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(properties.getAccessExpirationMs());
        String jti = UUID.randomUUID().toString();

        var builder = Jwts.builder()
                .id(jti)
                .subject(user.getPhone())
                .claim(CLAIM_TYPE, TYPE_ACCESS)
                .claim(CLAIM_USER_ID, user.getId())
                .claim(CLAIM_ROLE, user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt));

        if (user.getCooperativeId() != null) {
            builder.claim(CLAIM_COOP_ID, user.getCooperativeId());
        }

        return new GeneratedToken(builder.signWith(signingKey, Jwts.SIG.HS256).compact(), jti, expiresAt);
    }

    public GeneratedToken generateRefreshToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(properties.getRefreshExpirationMs());
        String jti = UUID.randomUUID().toString();

        String token = Jwts.builder()
                .id(jti)
                .subject(user.getPhone())
                .claim(CLAIM_TYPE, TYPE_REFRESH)
                .claim(CLAIM_USER_ID, user.getId())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        return new GeneratedToken(token, jti, expiresAt);
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getRemainingTtlMillis(Claims claims) {
        Date exp = claims.getExpiration();
        if (exp == null) {
            return 0L;
        }
        return Math.max(0L, exp.getTime() - System.currentTimeMillis());
    }

    public long getAccessExpirationSeconds() {
        return properties.getAccessExpirationMs() / 1000L;
    }

    public long getRefreshExpirationMillis() {
        return properties.getRefreshExpirationMs();
    }
}
