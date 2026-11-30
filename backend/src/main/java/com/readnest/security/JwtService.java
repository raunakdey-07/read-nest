package com.readnest.security;

import com.readnest.common.AuthUser;
import com.readnest.common.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;

/** Creates and reads JWT login tokens. The token carries the user's id, role, name and email. */
@Service
public class JwtService {

    private final SecretKey key;
    private final long expiryMs;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiry-minutes:1440}") long expiryMinutes) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET must be set. Generate one with: openssl rand -base64 48"
            );
        }

        byte[] bytes = Decoders.BASE64.decode(secret);

        if (bytes.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 32 bytes."
            );
        }

        this.key = Keys.hmacShaKeyFor(bytes);
        this.expiryMs = expiryMinutes * 60_000L;
    }

    public String create(AuthUser user) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(user.id())
                .claim("role", user.role().name())
                .claim("name", user.name())
                .claim("email", user.email())
                .issuedAt(new Date(now))
                .expiration(new Date(now + expiryMs))
                .signWith(key)
                .compact();
    }

    /** Throws io.jsonwebtoken.JwtException if the token is fake or expired. */
    public AuthUser parse(String token) {
        Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new AuthUser(
                c.getSubject(),
                Role.valueOf(c.get("role", String.class)),
                c.get("name", String.class),
                c.get("email", String.class));
    }
}
