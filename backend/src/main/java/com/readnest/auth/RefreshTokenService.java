package com.readnest.auth;

import com.readnest.common.ApiException;
import com.readnest.common.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Short access tokens (JWT, JWT_EXPIRY_MINUTES, e.g. 15 on a server) + a refresh token in an HttpOnly cookie.
 * When the access token runs out, the app calls POST /api/auth/refresh and quietly gets a new pair.
 */
@Service
public class RefreshTokenService {

    public record Issued(String token, long maxAgeSeconds) {}
    public record Rotated(String token, long maxAgeSeconds, Role role, String userId) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    static final long GRACE_MILLIS = 10_000;

    private final RefreshTokenRepository repo;
    private final long days;

    public RefreshTokenService(RefreshTokenRepository repo, @Value("${app.jwt.refresh-days:30}") long days) {
        this.repo = repo;
        this.days = days;
    }

    /** A brand-new login: new family. */
    @Transactional
    public Issued issue(Role role, String userId) {
        return create(role, userId, UUID.randomUUID().toString());
    }

    /** Uses a refresh token once and returns its replacement. Reuse of an old token cancels the whole family. */
    @Transactional(noRollbackFor = ApiException.class)
    public Rotated rotate(String raw) {
        if (raw == null || raw.isBlank()) throw ApiException.unauthorized("Please log in again");
        RefreshToken t = repo.findByTokenHash(hash(raw)).orElseThrow(() -> ApiException.unauthorized("Please log in again"));
        long now = System.currentTimeMillis();
        if (t.getRevokedAt() != null) {
            // two tabs refreshing at the same moment: the second one just lost the race (no alarm)
            if (now - t.getRevokedAt() < GRACE_MILLIS) throw ApiException.unauthorized("Already refreshed");
            repo.revokeFamily(t.getFamily(), now);   // an old token came back later: treat it as stolen
            throw ApiException.unauthorized("Please log in again");
        }
        if (t.getExpiresAt() < now) throw ApiException.unauthorized("Please log in again");
        if (repo.revokeIfActive(t.getId(), now) == 0) throw ApiException.unauthorized("Please log in again");
        Issued next = create(t.getRole(), t.getUserId(), t.getFamily());
        return new Rotated(next.token(), next.maxAgeSeconds(), t.getRole(), t.getUserId());
    }

    /** Log out: this device's login ends (its whole family). */
    @Transactional
    public void revoke(String raw) {
        if (raw == null || raw.isBlank()) return;
        repo.findByTokenHash(hash(raw)).ifPresent(t -> repo.revokeFamily(t.getFamily(), System.currentTimeMillis()));
    }

    @Transactional
    public int deleteExpired() {
        return repo.deleteExpired(System.currentTimeMillis() - 86_400_000L);
    }

    private Issued create(Role role, String userId, String family) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken t = new RefreshToken();
        t.setTokenHash(hash(raw));
        t.setUserId(userId);
        t.setRole(role);
        t.setFamily(family);
        t.setExpiresAt(System.currentTimeMillis() + days * 86_400_000L);
        repo.save(t);
        return new Issued(raw, days * 86_400L);
    }

    static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
