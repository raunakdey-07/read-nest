package com.readnest.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rules that protect a real server (APP_ENV=prod). */
@DisplayName("Production safety checks (PRD)")
class ProductionChecksTest {

    @Test
    @DisplayName("TC-PRD-001 · On a laptop (dev) admin sign-up with the invite code stays open")
    void devSignupOpen() {
        assertTrue(ProductionChecks.adminSignupOpen("dev", ProductionChecks.DEFAULT_INVITE_CODE));
        assertTrue(ProductionChecks.adminSignupOpen(null, ProductionChecks.DEFAULT_INVITE_CODE));
    }

    @Test
    @DisplayName("TC-PRD-002 · On a real server admin sign-up is closed with the default or an empty invite code")
    void prodDefaultClosed() {
        assertFalse(ProductionChecks.adminSignupOpen("prod", ProductionChecks.DEFAULT_INVITE_CODE));
        assertFalse(ProductionChecks.adminSignupOpen("prod", ""));
        assertFalse(ProductionChecks.adminSignupOpen("PROD", null));
    }

    @Test
    @DisplayName("TC-PRD-003 · On a real server a secret invite code opens admin sign-up")
    void prodSecretOpen() {
        assertTrue(ProductionChecks.adminSignupOpen("prod", "x7Kq-91mZ-secret"));
    }

    @Test
    @DisplayName("TC-PRD-004 · First-admin password: short, letters-only, numbers-only or demo passwords are refused")
    void weakAdminPasswords() {
        assertNotNull(ProductionChecks.adminPasswordProblem(null));
        assertNotNull(ProductionChecks.adminPasswordProblem("Short1"));
        assertNotNull(ProductionChecks.adminPasswordProblem("onlylettershere"));
        assertNotNull(ProductionChecks.adminPasswordProblem("123456789012"));
    }

    @Test
    @DisplayName("TC-PRD-005 · First-admin password: 12+ characters with letters and numbers is accepted")
    void goodAdminPassword() {
        assertNull(ProductionChecks.adminPasswordProblem("ReadNest2026Kolkata"));
    }

    @Test
    @DisplayName("TC-PRD-006 · Start-up warnings for missing email, missing/test Razorpay keys and localhost CORS")
    void warnings() {
        List<String> all = ProductionChecks.warnings("", "rzp_test_abc", List.of("http://localhost:5173"));
        assertEquals(3, all.size());
        assertTrue(all.get(0).contains("SMTP_HOST"));
        assertTrue(all.get(1).contains("TEST keys"));
        assertTrue(ProductionChecks.warnings("smtp-relay.brevo.com", "rzp_live_abc",
                List.of("https://app.readnest.in")).isEmpty());
        assertTrue(ProductionChecks.warnings("smtp.gmail.com", "", List.of("https://app.readnest.in")).get(0).contains("switched off"));
    }

    @Test
    @DisplayName("TC-PRD-007 · Every demo login is on the blocked list")
    void demoLogins() {
        assertEquals(5, ProductionChecks.DEMO_LOGINS.size());
        assertTrue(ProductionChecks.DEMO_LOGINS.stream().anyMatch(d -> d[0].equals("admin@readnest.local")));
    }

    @Test
    @DisplayName("TC-PRD-013 · Several-server warnings: local files, no Redis, long login tokens")
    void scaleWarnings() {
        List<String> all = ProductionChecks.scaleWarnings(true, "local", "", 1440);
        assertEquals(3, all.size());
        assertTrue(all.get(0).contains("STORAGE_TYPE=s3"));
        assertTrue(all.get(1).contains("REDIS_URL"));
        assertTrue(all.get(2).contains("JWT_EXPIRY_MINUTES=15"));
        assertTrue(ProductionChecks.scaleWarnings(true, "s3", "redis://r:6379", 15).isEmpty());
        assertTrue(ProductionChecks.scaleWarnings(false, "local", "", 15).isEmpty(), "one SQLite server: nothing to warn about");
    }
}
