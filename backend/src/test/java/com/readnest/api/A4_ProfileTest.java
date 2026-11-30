package com.readnest.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("A4 · Profile (PRO)")
class A4_ProfileTest extends ApiTestBase {

    @Test
    @DisplayName("TC-PRO-001 · View profile")
    void viewProfile() {
        Account s = newStudent();
        Res r = get("/api/me", s.token());
        expectStatus(r, 200);
        assertEquals("Test Student", r.body().path("name").asText());
        assertEquals(s.email(), r.body().path("email").asText());
        assertEquals("Kolkata", r.body().path("city").asText());
    }

    @Test
    @DisplayName("TC-PRO-002 · Update name, phone and city")
    void updateProfile() {
        Account s = newStudent();
        Res r = put("/api/me", map("name", "Riya D", "phone", "9123456780", "city", "Howrah", "lat", null, "lng", null), s.token());
        expectStatus(r, 200);
        Res again = get("/api/me", s.token());
        assertEquals("Riya D", again.body().path("name").asText());
        assertEquals("Howrah", again.body().path("city").asText());
        assertEquals("9123456780", again.body().path("phone").asText());
    }

    @Test
    @DisplayName("TC-PRO-002 · Owner can update the profile too (SQLite account)")
    void updateOwnerProfile() {
        Account o = newOwner();
        expectStatus(put("/api/me", map("name", "Owner Renamed", "phone", null, "city", "Kolkata"), o.token()), 200);
        assertEquals("Owner Renamed", get("/api/me", o.token()).body().path("name").asText());
    }

    @Test
    @DisplayName("TC-PRO-003 · Profile name too short is refused and the old name kept")
    void nameTooShort() {
        Account s = newStudent();
        expectStatus(put("/api/me", map("name", "R", "city", "Kolkata"), s.token()), 400);
        assertEquals("Test Student", get("/api/me", s.token()).body().path("name").asText());
    }
}
