package com.readnest.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Start-up safety checks of the login-token secret. No database needed. */
class JwtServiceTest {

    private static final String STRONG = Base64.getEncoder().encodeToString("a-very-long-random-production-secret-0123456789".getBytes());

    @Test
    @DisplayName("TC-SEC-013 · A missing or blank secret is refused")
    void missingSecret() {
        for (String missing : new String[] {null, "", "   "}) {
            IllegalStateException e = assertThrows(IllegalStateException.class, () -> new JwtService(missing, 60));
            assertTrue(e.getMessage().contains("JWT_SECRET must be set"), e.getMessage());
        }
    }

    @Test
    @DisplayName("TC-SEC-014 · A secret shorter than 32 bytes is refused")
    void shortSecret() {
        String shortSecret = Base64.getEncoder().encodeToString("only-20-bytes-long!!".getBytes());
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new JwtService(shortSecret, 60));
        assertTrue(e.getMessage().contains("at least 32 bytes"), e.getMessage());
    }

    @Test
    @DisplayName("TC-SEC-014 · A strong secret is accepted")
    void strongSecret() {
        assertDoesNotThrow(() -> new JwtService(STRONG, 60));
    }
}
