package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("B6 · Self check-in & reviews (CHK, REV)")
class B6_CheckInReviewTest extends ApiTestBase {

    private String deskCode(OwnerLib ol) {
        Res r = get("/api/owner/libraries/" + ol.libraryId() + "/checkin-code", ol.owner().token());
        expectStatus(r, 200);
        return r.body().path("code").asText();
    }

    private Res selfCheckIn(Account s, JsonNode b, double lat, double lng, String code) {
        return post("/api/bookings/" + b.path("id").asLong() + "/self-check-in", map("lat", lat, "lng", lng, "code", code), s.token());
    }

    /** Student with a booking for the slot running now at a fresh library. Skipped at night. */
    private record Setup(OwnerLib ol, Account student, JsonNode booking, String code) {}

    private Setup todayBooking(String name) {
        String slot = slotNow();
        OwnerLib ol = newApprovedLibrary(name + " " + RUN);
        String code = deskCode(ol);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), slot, null);
        return new Setup(ol, s, b, code);
    }

    @Test
    @DisplayName("TC-CHK-001 · Check in at the library with the desk QR (scanned text)")
    void checkInWithQr() {
        Setup x = todayBooking("Check In QR");
        String qr = get("/api/owner/libraries/" + x.ol().libraryId() + "/checkin-code", x.ol().owner().token()).body().path("qrPayload").asText();
        Res r = selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), qr);
        expectStatus(r, 200);
        assertEquals("CHECKED_IN", r.body().path("status").asText());
    }

    @Test
    @DisplayName("TC-CHK-002 · Check in by typing the 6-character desk code")
    void checkInTyped() {
        Setup x = todayBooking("Check In Typed");
        Res r = selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), x.code().toLowerCase());
        expectStatus(r, 200);
        assertEquals("CHECKED_IN", r.body().path("status").asText());
    }

    @Test
    @DisplayName("TC-CHK-003 · Too far away (right code, GPS 5 km off)")
    void tooFar() {
        Setup x = todayBooking("Too Far");
        expectError(selfCheckIn(x.student(), x.booking(), x.ol().lat() + 0.05, x.ol().lng(), x.code()), 400, "You seem to be");
    }

    @Test
    @DisplayName("TC-CHK-005 · Too early: booking for another day")
    void notToday() {
        OwnerLib ol = newApprovedLibrary("Not Today " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(2), "MORNING", null);
        expectError(selfCheckIn(s, b, ol.lat(), ol.lng(), deskCode(ol)), 400, "not today");
    }

    @Test
    @DisplayName("TC-CHK-005 · Too early: more than 1 hour before today's slot (before 16:00 only)")
    void tooEarlyToday() {
        assumeTrue(LocalTime.now().getHour() < 15, "Skipped: run before 15:00 so the Evening slot is more than 1 hour away");
        OwnerLib ol = newApprovedLibrary("Too Early " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), "EVENING", null);
        expectError(selfCheckIn(s, b, ol.lat(), ol.lng(), deskCode(ol)), 400, "Self check-in opens 1 hour before");
    }

    @Test
    @DisplayName("TC-CHK-006 · Wrong desk code")
    void wrongCode() {
        Setup x = todayBooking("Wrong Code");
        expectError(selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), "ZZZ999"), 400, "isn't this library's check-in code");
    }

    @Test
    @DisplayName("TC-CHK-007 · After 5 wrong codes even the right one is refused")
    void fiveWrong() {
        Setup x = todayBooking("Five Wrong");
        for (int i = 0; i < 5; i++) expectStatus(selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), "ZZZ999"), 400);
        expectError(selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), x.code()), 400, "Too many wrong codes");
    }

    @Test
    @DisplayName("TC-CHK-008 · Old desk code stops working after the owner rotates it")
    void rotated() {
        Setup x = todayBooking("Rotated");
        Res rotated = post("/api/owner/libraries/" + x.ol().libraryId() + "/checkin-code/rotate", null, x.ol().owner().token());
        expectStatus(rotated, 200);
        String newCode = rotated.body().path("code").asText();
        if (!newCode.equals(x.code())) {
            expectStatus(selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), x.code()), 400);
        }
        expectStatus(selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), newCode), 200);
    }

    @Test
    @DisplayName("TC-CHK-009 · Library without a desk code: check in at the desk")
    void noDeskCode() {
        String slot = slotNow();
        OwnerLib ol = newApprovedLibrary("No Desk Code " + RUN);   // owner never opened the desk QR page
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), slot, null);
        expectError(selfCheckIn(s, b, ol.lat(), ol.lng(), "ABC123"), 400, "hasn't put up its check-in QR yet");
    }

    @Test
    @DisplayName("TC-CHK-012 · A cancelled booking cannot check in")
    void cancelledCannot() {
        Setup x = todayBooking("Cancelled Check In");
        expectStatus(post("/api/bookings/" + x.booking().path("id").asLong() + "/cancel", null, x.student().token()), 200);
        expectError(selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), x.code()), 400, "Booking is CANCELLED");
    }

    @Test
    @DisplayName("TC-CHK-013 · Faked GPS alone is not enough (wrong code at the right place)")
    void fakeGps() {
        Setup x = todayBooking("Fake GPS");
        Res r = selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), "AAAAAA");
        expectStatus(r, 400);
    }

    @Test
    @DisplayName("TC-CHK-013 · Another library's poster is refused")
    void otherPoster() {
        Setup x = todayBooking("Own Poster");
        OwnerLib other = newApprovedLibrary("Other Poster " + RUN);
        String otherQr = get("/api/owner/libraries/" + other.libraryId() + "/checkin-code", other.owner().token()).body().path("qrPayload").asText();
        expectStatus(selfCheckIn(x.student(), x.booking(), x.ol().lat(), x.ol().lng(), otherQr), 400);
    }

    // ---------------------------------------------------------------- reviews

    private Setup checkedIn(String name) {
        Setup x = todayBooking(name);
        expectStatus(post("/api/owner/bookings/" + x.booking().path("code").asText() + "/check-in", null, x.ol().owner().token()), 200);
        return x;
    }

    private Res review(Setup x, int rating, String text) {
        return post("/api/bookings/" + x.booking().path("id").asLong() + "/review", map("rating", rating, "text", text), x.student().token());
    }

    @Test
    @DisplayName("TC-REV-001 · Review after a visit shows on the library page")
    void reviewAfterVisit() {
        Setup x = checkedIn("Review Ok");
        expectStatus(review(x, 4, "Quiet and clean"), 200);
        Res list = get("/api/libraries/" + x.ol().libraryId() + "/reviews", null);
        assertTrue(list.raw().contains("Quiet and clean"));
        assertEquals(4.0, get("/api/libraries/" + x.ol().libraryId(), null).body().path("rating").asDouble(), 0.01);
    }

    @Test
    @DisplayName("TC-REV-002 · Review before checking in is refused")
    void reviewBeforeVisit() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        Res r = post("/api/bookings/" + b.path("id").asLong() + "/review", map("rating", 5, "text", "Nice"), s.token());
        expectError(r, 400, "after you have checked in");
    }

    @Test
    @DisplayName("TC-REV-003 · Reviewing the same visit twice is refused")
    void reviewTwice() {
        Setup x = checkedIn("Review Twice");
        expectStatus(review(x, 5, "Great"), 200);
        expectError(review(x, 4, "Again"), 409, "already reviewed");
    }

    @Test
    @DisplayName("TC-REV-004 · Rating must be 1 to 5")
    void ratingRange() {
        Setup x = checkedIn("Review Range");
        expectStatus(review(x, 0, "zero"), 400);
        expectStatus(review(x, 6, "six"), 400);
    }

    @Test
    @DisplayName("TC-REV-005 · Review text over 1000 characters is refused")
    void longText() {
        Setup x = checkedIn("Review Long");
        expectStatus(review(x, 3, "a".repeat(1001)), 400);
    }

    @Test
    @DisplayName("TC-REV-006 · Stars only (no text) is accepted")
    void starsOnly() {
        Setup x = checkedIn("Review Stars");
        expectStatus(review(x, 5, null), 200);
    }

    @Test
    @DisplayName("TC-REV-007 · Script in review text is stored as plain text")
    void scriptText() {
        Setup x = checkedIn("Review Script");
        String evil = "<script>alert(1)</script>";
        expectStatus(review(x, 3, evil), 200);
        Res list = get("/api/libraries/" + x.ol().libraryId() + "/reviews", null);
        assertEquals("application/json", list.headers().firstValue("Content-Type").orElse("").split(";")[0]);
        assertTrue(list.raw().contains("alert(1)"), "kept as text; the page shows it as text (React escapes it)");
    }
}
