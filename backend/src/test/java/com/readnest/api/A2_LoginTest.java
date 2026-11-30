package com.readnest.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@DisplayName("A2 · Login with password & page access (LOG, SES)")
class A2_LoginTest extends ApiTestBase {

    private Res login(String ip, String role, String email, String password) {
        return postFrom(ip, "/api/auth/login", map("role", role, "email", email, "password", password));
    }

    @Test
    @DisplayName("TC-LOG-001 · Student login with correct details")
    void studentLogin() {
        Account s = newStudent();
        Res r = login(newIp(), "CONSUMER", s.email(), s.password());
        expectStatus(r, 200);
        assertEquals("CONSUMER", r.body().path("user").path("role").asText());
        assertFalse(r.body().path("token").asText().isEmpty());
    }

    @Test
    @DisplayName("TC-LOG-002 · Owner login with correct details")
    void ownerLogin() {
        Res r = login(newIp(), "LIBRARIAN", "owner@readnest.local", "Owner@123");
        expectStatus(r, 200);
        assertEquals("LIBRARIAN", r.body().path("user").path("role").asText());
    }

    @Test
    @DisplayName("TC-LOG-003 · Admin login with correct details")
    void adminLogin() {
        Res r = login(newIp(), "ADMIN", "admin@readnest.local", "Admin@123");
        expectStatus(r, 200);
        assertEquals("ADMIN", r.body().path("user").path("role").asText());
    }

    @Test
    @DisplayName("TC-LOG-004 · Wrong password")
    void wrongPassword() {
        Account s = newStudent();
        expectError(login(newIp(), "CONSUMER", s.email(), "Wrong@999"), 401, "Wrong email or password");
    }

    @Test
    @DisplayName("TC-LOG-005 · Unknown email gives the same message")
    void unknownEmail() {
        expectError(login(newIp(), "CONSUMER", uniqueEmail("nobody"), "Test@123"), 401, "Wrong email or password");
    }

    @Test
    @DisplayName("TC-LOG-006 · Student account on the owner login is refused")
    void studentAsOwner() {
        Account s = newStudent();
        expectError(login(newIp(), "LIBRARIAN", s.email(), s.password()), 401, "Wrong email or password");
    }

    @Test
    @DisplayName("TC-LOG-007 · Owner account on the admin login is refused")
    void ownerAsAdmin() {
        Account o = newOwner();
        expectError(login(newIp(), "ADMIN", o.email(), o.password()), 401, "Wrong email or password");
    }

    @Test
    @DisplayName("TC-LOG-008 · Blocked account cannot log in")
    void blockedCannotLogin() {
        Account s = newStudent();
        expectStatus(patch("/api/admin/users/CONSUMER/" + s.id() + "/active", map("active", false), adminToken()), 200);
        expectError(login(newIp(), "CONSUMER", s.email(), s.password()), 403, "blocked by an admin");
    }

    @Test
    @DisplayName("TC-LOG-009 · 11th login try within 15 minutes is refused")
    void loginLimit() {
        Account s = newStudent();
        String ip = newIp();
        for (int i = 0; i < 10; i++) expectStatus(login(ip, "CONSUMER", s.email(), "Wrong@999"), 401);
        expectError(login(ip, "CONSUMER", s.email(), s.password()), 400, "Too many login attempts");
    }

    @Test
    @DisplayName("TC-LOG-013 · Empty fields are refused")
    void emptyFields() {
        expectStatus(login(newIp(), "CONSUMER", "", ""), 400);
    }

    @Test
    @DisplayName("TC-LOG-014 · Login returns a JWT token that opens private pages")
    void tokenWorks() {
        Account s = newStudent();
        String token = login(newIp(), "CONSUMER", s.email(), s.password()).body().path("token").asText();
        assertEquals(3, token.split("\\.").length, "a JWT has 3 parts");
        Res me = get("/api/me", token);
        expectStatus(me, 200);
        assertEquals(s.email(), me.body().path("email").asText());
    }

    @Test
    @DisplayName("TC-LOG-017 · Expired or broken token is refused")
    void badToken() {
        String expired = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4Iiwicm9sZSI6IkNPTlNVTUVSIiwiZXhwIjoxNjAwMDAwMDAwfQ.abc";
        expectStatusIn(get("/api/me", expired), 401, 403);
    }

    @Test
    @DisplayName("TC-SES-002 · Student pages need a login")
    void privateNeedsLogin() {
        expectStatusIn(get("/api/bookings/mine", null), 401, 403);
    }

    @Test
    @DisplayName("TC-SES-003 · Student cannot use owner APIs")
    void studentNotOwner() {
        expectStatus(get("/api/owner/libraries", newStudent().token()), 403);
    }

    @Test
    @DisplayName("TC-SES-004 · Owner cannot use admin APIs")
    void ownerNotAdmin() {
        expectStatus(get("/api/admin/libraries?status=PENDING", newOwner().token()), 403);
    }
}
