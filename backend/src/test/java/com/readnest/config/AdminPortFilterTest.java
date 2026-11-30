package com.readnest.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The admin API answers only on its own port (8082); students and owners use 8080. */
@DisplayName("Separate admin port (PORT)")
class AdminPortFilterTest {

    private final AdminPortFilter filter = new AdminPortFilter(8082);

    @Test
    @DisplayName("TC-PORT-001 · Admin API is refused on the student/owner port 8080")
    void adminBlockedOnMainPort() {
        assertTrue(filter.blocked("/api/admin/settings", 8080));
        assertTrue(filter.blocked("/api/admin", 8080));
        assertTrue(filter.blocked("/api/admin/users/5/suspend", 8080));
    }

    @Test
    @DisplayName("TC-PORT-002 · Admin API works on the admin port 8082")
    void adminAllowedOnAdminPort() {
        assertFalse(filter.blocked("/api/admin/settings", 8082));
        assertFalse(filter.blocked("/api/admin", 8082));
    }

    @Test
    @DisplayName("TC-PORT-003 · Login, profile and student/owner APIs work on both ports")
    void otherPathsOnBothPorts() {
        for (String p : new String[]{"/api/auth/login", "/api/me", "/api/notifications", "/api/bookings/mine",
                "/api/owner/libraries", "/api/libraries/nearby", "/api/health"}) {
            assertFalse(filter.blocked(p, 8080), p);
            assertFalse(filter.blocked(p, 8082), p);
        }
    }

    @Test
    @DisplayName("TC-PORT-004 · A path that only starts like 'admin' is not mistaken for the admin API")
    void lookAlikePath() {
        assertFalse(filter.blocked("/api/administrator-guide", 8080));
        assertFalse(filter.blocked("/api/adminx/settings", 8080));
    }

    @Test
    @DisplayName("TC-PORT-005 · Admin port 0 = one port for everything (tests, Render)")
    void switchedOff() {
        AdminPortFilter off = new AdminPortFilter(0);
        assertFalse(off.blocked("/api/admin/settings", 8080));
        assertFalse(off.blocked("/api/admin/settings", 10000));
    }
}
