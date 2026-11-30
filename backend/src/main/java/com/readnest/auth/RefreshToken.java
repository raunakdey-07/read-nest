package com.readnest.auth;

import com.readnest.common.Role;
import jakarta.persistence.*;

/**
 * A long-lived "stay logged in" token (30 days), kept in an HttpOnly cookie that page scripts cannot read.
 * Only its SHA-256 hash is stored. Every use replaces it with a new one (rotation); using an old one again
 * means it was stolen, so the whole family (that login on that device) is cancelled.
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private String userId;             // MongoDB id for students, staff_users.id for owners/admins

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false, length = 64)
    private String family;             // one per login; all its rotated tokens share it

    private long createdAt = System.currentTimeMillis();
    private long expiresAt;
    private Long revokedAt;

    public Long getId() { return id; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public String getFamily() { return family; }
    public void setFamily(String family) { this.family = family; }
    public long getCreatedAt() { return createdAt; }
    public long getExpiresAt() { return expiresAt; }
    public void setExpiresAt(long expiresAt) { this.expiresAt = expiresAt; }
    public Long getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Long revokedAt) { this.revokedAt = revokedAt; }
}
