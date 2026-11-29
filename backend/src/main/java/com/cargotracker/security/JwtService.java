package com.cargotracker.security;

import com.cargotracker.dto.auth.TokenPair;
import com.cargotracker.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Выпуск и проверка JWT (HS256). Тип токена зашит в claim "typ",
 * поэтому refresh-токен нельзя подставить вместо access-токена.
 */
@Service
public class JwtService {

    public static final String CLAIM_TYPE = "typ";
    public static final String CLAIM_USER_ID = "uid";
    public static final String CLAIM_ROLE = "role";
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private final SecretKey signingKey;
    private final long accessTokenTtlMs;
    private final long refreshTokenTtlMs;

    public JwtService(@Value("${jwt.secret}") String secret,
                      @Value("${jwt.access-token-expiration-ms}") long accessTokenTtlMs,
                      @Value("${jwt.refresh-token-expiration-ms}") long refreshTokenTtlMs) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("jwt.secret должен быть не короче 32 байт (HS256)");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenTtlMs = accessTokenTtlMs;
        this.refreshTokenTtlMs = refreshTokenTtlMs;
    }

    public TokenPair generateTokenPair(User user) {
        Instant now = Instant.now();
        return new TokenPair(
                buildToken(user, TYPE_ACCESS, now, now.plusMillis(accessTokenTtlMs)),
                buildToken(user, TYPE_REFRESH, now, now.plusMillis(refreshTokenTtlMs)),
                accessTokenTtlMs / 1000);
    }

    /** Возвращает пользователя из access-токена; бросает JwtException, если токен невалиден. */
    public AuthUser readAuthUser(String token, String expectedType) {
        Claims claims = parse(token);
        if (!expectedType.equals(claims.get(CLAIM_TYPE, String.class))) {
            throw new JwtException("Неверный тип токена: " + claims.get(CLAIM_TYPE));
        }
        Long userId = Long.valueOf(String.valueOf(claims.get(CLAIM_USER_ID)));
        return new AuthUser(userId, claims.getSubject(),
                com.cargotracker.entity.Role.valueOf(claims.get(CLAIM_ROLE, String.class)));
    }

    public long getRefreshTokenTtlMs() {
        return refreshTokenTtlMs;
    }

    private String buildToken(User user, String type, Instant issuedAt, Instant expiresAt) {
        return Jwts.builder()
                .subject(user.getUsername())
                .claim(CLAIM_USER_ID, user.getId())
                .claim(CLAIM_ROLE, user.getRole().name())
                .claim(CLAIM_TYPE, type)
                .issuer("cargo-tracker")
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    private Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer("cargo-tracker")
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
