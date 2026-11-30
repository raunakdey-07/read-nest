package com.readnest.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("A1 · Registration (REG)")
class A1_RegistrationTest extends ApiTestBase {

    private Res reg(String role, String name, String email, String password, String adminCode) {
        return post("/api/auth/register", map("role", role, "name", name, "email", email, "password", password,
                "phone", null, "city", "Kolkata", "lat", null, "lng", null, "adminCode", adminCode), null);
    }

    @Test
    @DisplayName("TC-REG-001 · Student registers with valid details (saved in MongoDB)")
    void studentRegisters() {
        Res r = reg("CONSUMER", "Riya Das", uniqueEmail("riya"), "Riya@123", null);
        expectStatus(r, 200);
        assertFalse(r.body().path("token").asText().isEmpty(), "token returned");
        assertEquals("CONSUMER", r.body().path("user").path("role").asText());
        assertEquals("MongoDB", r.body().path("user").path("store").asText());
    }

    @Test
    @DisplayName("TC-REG-002 · Owner registers with valid details (saved in SQLite)")
    void ownerRegisters() {
        Res r = reg("LIBRARIAN", "Owner One", uniqueEmail("owner"), "Owner@123", null);
        expectStatus(r, 200);
        assertEquals("LIBRARIAN", r.body().path("user").path("role").asText());
        assertEquals("SQLite", r.body().path("user").path("store").asText());
    }

    @Test
    @DisplayName("TC-REG-003 · Admin registers with the correct invite code")
    void adminWithCode() {
        Res r = reg("ADMIN", "Admin Two", uniqueEmail("admin"), "Admin@123", "READNEST-ADMIN-2026");
        expectStatus(r, 200);
        assertEquals("ADMIN", r.body().path("user").path("role").asText());
    }

    @Test
    @DisplayName("TC-REG-004 · Admin register with wrong invite code is refused")
    void adminWrongCode() {
        expectError(reg("ADMIN", "Admin Bad", uniqueEmail("admin"), "Admin@123", "WRONG-123"), 403, "Wrong admin invite code");
    }

    @Test
    @DisplayName("TC-REG-005 · Duplicate email is refused")
    void duplicateEmail() {
        String email = uniqueEmail("dup");
        expectStatus(reg("CONSUMER", "First", email, "Test@123", null), 200);
        expectError(reg("CONSUMER", "Second", email, "Test@123", null), 409, "already exists");
    }

    @Test
    @DisplayName("TC-REG-006 · Same email can be used for a student and an owner (separate accounts)")
    void sameEmailOtherRole() {
        String email = uniqueEmail("both");
        expectStatus(reg("CONSUMER", "Student Side", email, "Test@123", null), 200);
        Res owner = reg("LIBRARIAN", "Owner Side", email, "Test@123", null);
        expectStatus(owner, 200);
    }

    @Test
    @DisplayName("TC-REG-007 · Password shorter than 6 characters is refused")
    void shortPassword() {
        Res r = reg("CONSUMER", "Short Pass", uniqueEmail("short"), "abc12", null);
        expectStatus(r, 400);
        assertTrue(r.msg().startsWith("password"), r.msg());
    }

    @Test
    @DisplayName("TC-REG-008 · Password of exactly 6 characters is accepted")
    void sixCharPassword() {
        expectStatus(reg("CONSUMER", "Six Pass", uniqueEmail("six"), "abc123", null), 200);
    }

    @Test
    @DisplayName("TC-REG-009 · Password longer than 72 characters is refused")
    void longPassword() {
        expectStatus(reg("CONSUMER", "Long Pass", uniqueEmail("long"), "a".repeat(73), null), 400);
    }

    @Test
    @DisplayName("TC-REG-010 · Name with 1 character is refused")
    void oneCharName() {
        Res r = reg("CONSUMER", "R", uniqueEmail("r"), "Test@123", null);
        expectStatus(r, 400);
        assertTrue(r.msg().startsWith("name"), r.msg());
    }

    @Test
    @DisplayName("TC-REG-011 · Name with 61 characters is refused")
    void longName() {
        expectStatus(reg("CONSUMER", "N".repeat(61), uniqueEmail("n"), "Test@123", null), 400);
    }

    @Test
    @DisplayName("TC-REG-012 · Invalid email format is refused")
    void badEmail() {
        expectStatus(reg("CONSUMER", "Bad Mail", "riya@", "Test@123", null), 400);
        expectStatus(reg("CONSUMER", "Bad Mail", "riya.example.com", "Test@123", null), 400);
    }

    @Test
    @DisplayName("TC-REG-013 · Required fields empty are refused")
    void emptyFields() {
        expectStatus(post("/api/auth/register", map(), null), 400);
        expectStatus(reg("CONSUMER", "", "", "", null), 400);
    }

    @Test
    @DisplayName("TC-REG-014 · Phone number is optional")
    void phoneOptional() {
        expectStatus(reg("CONSUMER", "No Phone", uniqueEmail("nophone"), "Test@123", null), 200);
    }

    @Test
    @DisplayName("TC-REG-017 · Email is saved in lower case (login works in any case)")
    void emailLowerCase() {
        String email = uniqueEmail("MixedCase");
        expectStatus(reg("CONSUMER", "Mixed Case", email.toUpperCase(), "Test@123", null), 200);
        Res login = post("/api/auth/login", map("role", "CONSUMER", "email", email.toLowerCase(), "password", "Test@123"), null);
        expectStatus(login, 200);
        assertEquals(email.toLowerCase(), login.body().path("user").path("email").asText());
    }

    @Test
    @DisplayName("TC-REG-018 · Spaces around the email give a clear answer, never a server error")
    void emailWithSpaces() {
        Res r = reg("CONSUMER", "Spaces", "  " + uniqueEmail("spaces") + "  ", "Test@123", null);
        assertTrue(r.status() == 200 || r.status() == 400, "Got HTTP " + r.status() + ": " + r.raw());
    }

    @Test
    @DisplayName("TC-REG-019 · Password is never returned and is stored hashed (login with it works)")
    void passwordHashed() {
        String email = uniqueEmail("hash");
        Res r = reg("CONSUMER", "Hash Check", email, "Secret@123", null);
        expectStatus(r, 200);
        assertFalse(r.raw().contains("Secret@123"), "password must not appear in the response");
        assertFalse(r.raw().toLowerCase().contains("passwordhash"), "hash must not appear in the response");
        expectStatus(post("/api/auth/login", map("role", "CONSUMER", "email", email, "password", "Secret@123"), null), 200);
    }

    @Test
    @DisplayName("TC-REG-020 · Sending the same registration twice creates only one account")
    void doubleSubmit() {
        String email = uniqueEmail("double");
        Res a = reg("CONSUMER", "Double", email, "Test@123", null);
        Res b = reg("CONSUMER", "Double", email, "Test@123", null);
        expectStatus(a, 200);
        assertNotEquals(200, b.status(), "second identical registration must be refused");
    }
}
