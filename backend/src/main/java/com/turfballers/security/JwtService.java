package com.turfballers.security;

import com.turfballers.entity.AdminUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Date;

@Component
public class JwtService {
    private final SecretKey key;
    private final Duration lifetime;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-minutes}") long minutes) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0) {
            bytes = new byte[48];
            new SecureRandom().nextBytes(bytes);
            LoggerFactory.getLogger(JwtService.class)
                    .warn("JWT_SECRET is not set; using a random key, so sign-ins end when the server restarts.");
        }
        this.key = Keys.hmacShaKeyFor(bytes); // rejects keys shorter than 32 bytes
        this.lifetime = Duration.ofMinutes(minutes);
    }

    public String issue(AdminUser admin) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(admin.email)
                .claim("ver", admin.tokenVersion)
                .issuedAt(new Date(now))
                .expiration(new Date(now + lifetime.toMillis()))
                .signWith(key)
                .compact();
    }

    /** Throws if the signature is wrong or the token has expired. */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
