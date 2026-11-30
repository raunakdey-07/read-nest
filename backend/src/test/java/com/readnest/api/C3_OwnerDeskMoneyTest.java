package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("C3 · Owner desk work, desk QR, earnings, insights, reviews & home (OBK, DQR, ERN, INS, ORV, OHM)")
class C3_OwnerDeskMoneyTest extends ApiTestBase {

    private Res ownerAction(OwnerLib ol, String code, String action) {
        return post("/api/owner/bookings/" + code + "/" + action, null, ol.owner().token());
    }

    /** A booking for today (any time of day until 22:00). */
    private JsonNode todayBooking(OwnerLib ol, Account s, int seatIndex) {
        slotNow();
        return book(s, ol.libraryId(), ownerSeatIds(ol).get(seatIndex), date(0), "EVENING", null);
    }

    // ---------------------------------------------------------------- desk

    @Test
    @DisplayName("TC-OBK-001 / TC-OBK-002 · Bookings list for a date")
    void listForDate() {
        OwnerLib ol = newApprovedLibrary("Desk List " + RUN);
        String d = nextDate();
        JsonNode b = book(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), d, "MORNING", null);
        Res r = get("/api/owner/bookings?date=" + d, ol.owner().token());
        expectStatus(r, 200);
        assertEquals(1, r.body().size());
        assertEquals(b.path("code").asText(), r.body().get(0).path("code").asText());
        assertEquals("Test Student", r.body().get(0).path("consumerName").asText());
        assertEquals(0, get("/api/owner/bookings?date=" + date(29), ol.owner().token()).body().size());
    }

    @Test
    @DisplayName("TC-OBK-003 · Check in by booking code")
    void checkIn() {
        OwnerLib ol = newApprovedLibrary("Desk Check In " + RUN);
        Account s = newStudent();
        JsonNode b = todayBooking(ol, s, 0);
        Res r = ownerAction(ol, b.path("code").asText(), "check-in");
        expectStatus(r, 200);
        assertEquals("CHECKED_IN", r.body().path("status").asText());
        assertTrue(get("/api/notifications", s.token()).raw().contains("Checked in"));
    }

    @Test
    @DisplayName("TC-OBK-004 · Unknown booking code")
    void unknownCode() {
        OwnerLib ol = newApprovedLibrary("Desk Unknown " + RUN);
        expectStatusIn(ownerAction(ol, "RNXXXXXX", "check-in"), 400, 404);
    }

    @Test
    @DisplayName("TC-OBK-005 · Code from another library is refused")
    void otherLibraryCode() {
        OwnerLib a = newApprovedLibrary("Desk A " + RUN);
        OwnerLib b = newApprovedLibrary("Desk B " + RUN);
        JsonNode booking = todayBooking(a, newStudent(), 0);
        expectStatusIn(ownerAction(b, booking.path("code").asText(), "check-in"), 403, 404);
    }

    @Test
    @DisplayName("TC-OBK-006 · Mark paid")
    void markPaid() {
        OwnerLib ol = newApprovedLibrary("Desk Paid " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", "PAY_AT_LIBRARY");
        Res r = ownerAction(ol, b.path("code").asText(), "mark-paid");
        expectStatus(r, 200);
        assertTrue(r.body().path("paid").asBoolean());
        assertTrue(get("/api/notifications", s.token()).raw().contains("Payment received"));
    }

    @Test
    @DisplayName("TC-OBK-007 · Check out a checked-in student")
    void checkOut() {
        OwnerLib ol = newApprovedLibrary("Desk Out " + RUN);
        JsonNode b = todayBooking(ol, newStudent(), 0);
        expectStatus(ownerAction(ol, b.path("code").asText(), "check-in"), 200);
        Res r = ownerAction(ol, b.path("code").asText(), "check-out");
        expectStatus(r, 200);
        assertEquals("COMPLETED", r.body().path("status").asText());
    }

    @Test
    @DisplayName("TC-OBK-008 · Check out without check-in is refused")
    void checkOutFirst() {
        OwnerLib ol = newApprovedLibrary("Desk Out Early " + RUN);
        JsonNode b = todayBooking(ol, newStudent(), 0);
        expectError(ownerAction(ol, b.path("code").asText(), "check-out"), 400, "Student is not checked in");
    }

    @Test
    @DisplayName("TC-OBK-009 · Cancelled booking cannot be checked in")
    void checkInCancelled() {
        OwnerLib ol = newApprovedLibrary("Desk Cancelled " + RUN);
        Account s = newStudent();
        JsonNode b = todayBooking(ol, s, 0);
        expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token()), 200);
        expectError(ownerAction(ol, b.path("code").asText(), "check-in"), 400, "Booking is CANCELLED");
    }

    @Test
    @DisplayName("TC-OBK-010 · Booking for another day cannot be checked in today")
    void checkInOtherDay() {
        OwnerLib ol = newApprovedLibrary("Desk Tomorrow " + RUN);
        JsonNode b = book(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), date(1), "MORNING", null);
        expectError(ownerAction(ol, b.path("code").asText(), "check-in"), 400, "not today");
    }

    // ---------------------------------------------------------------- desk QR

    @Test
    @DisplayName("TC-DQR-001 / TC-DQR-005 · Create the desk QR")
    void deskQr() {
        OwnerLib ol = newApprovedLibrary("Desk QR " + RUN);
        Res r = get("/api/owner/libraries/" + ol.libraryId() + "/checkin-code", ol.owner().token());
        expectStatus(r, 200);
        assertTrue(r.body().path("code").asText().matches("[A-Z0-9]{6}"));
        assertTrue(r.body().path("qrPayload").asText().startsWith("READNEST-CHECKIN:"));
        assertEquals("Desk QR " + RUN, r.body().path("libraryName").asText());
        assertEquals(r.body().path("code").asText(),
                get("/api/owner/libraries/" + ol.libraryId() + "/checkin-code", ol.owner().token()).body().path("code").asText(),
                "same code until rotated");
    }

    @Test
    @DisplayName("TC-DQR-003 · Rotate the desk code")
    void rotate() {
        OwnerLib ol = newApprovedLibrary("Desk Rotate " + RUN);
        String first = get("/api/owner/libraries/" + ol.libraryId() + "/checkin-code", ol.owner().token()).body().path("code").asText();
        String second = post("/api/owner/libraries/" + ol.libraryId() + "/checkin-code/rotate", null, ol.owner().token()).body().path("code").asText();
        assertNotEquals(first, second);
    }

    @Test
    @DisplayName("TC-DQR-001 · Another owner cannot read my desk code")
    void deskQrOthers() {
        OwnerLib a = newApprovedLibrary("Desk QR A " + RUN);
        OwnerLib b = newApprovedLibrary("Desk QR B " + RUN);
        expectStatusIn(get("/api/owner/libraries/" + a.libraryId() + "/checkin-code", b.owner().token()), 403, 404);
    }

    // ---------------------------------------------------------------- earnings

    @Test
    @DisplayName("TC-ERN-001 / TC-ERN-002 · Earnings and commission")
    void earnings() {
        OwnerLib ol = newApprovedLibrary("Earnings " + RUN);
        expectStatus(patch("/api/admin/libraries/" + ol.libraryId() + "/commission", map("percent", 10), adminToken()), 200);
        Account s = newStudent();
        topUp(s, 1000);
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", "WALLET");
        Res e = get("/api/owner/earnings", ol.owner().token());
        expectStatus(e, 200);
        int amount = b.path("amount").asInt();
        assertEquals(10, e.body().path("commissionPercent").asInt());
        assertEquals(amount, e.body().path("grossPaid").asInt());
        assertEquals(amount * 10 / 100.0, e.body().path("commission").asInt(), 1.0);
        assertEquals(amount - e.body().path("commission").asInt(), e.body().path("netEarnings").asInt());
    }

    private Res bank(OwnerLib ol, String holder, String ifsc, String account) {
        return put("/api/owner/bank", map("holderName", holder, "bankName", "State Bank of India", "ifsc", ifsc, "accountNumber", account), ol.owner().token());
    }

    @Test
    @DisplayName("TC-ERN-003 · Save bank account (number masked)")
    void saveBank() {
        OwnerLib ol = newApprovedLibrary("Bank " + RUN);
        Res r = bank(ol, "Test Owner", "SBIN0001234", "123456789012");
        expectStatus(r, 200);
        assertTrue(r.body().path("saved").asBoolean());
        assertFalse(r.raw().contains("123456789012"), "full account number never returned");
    }

    @Test
    @DisplayName("TC-ERN-004 · Account number must be 9-18 digits")
    void accountLength() {
        OwnerLib ol = newApprovedLibrary("Bank Len " + RUN);
        expectError(bank(ol, "Test Owner", "SBIN0001234", "12345678"), 400, "9 to 18 digits");
        expectError(bank(ol, "Test Owner", "SBIN0001234", "1234567890123456789"), 400, "9 to 18 digits");
    }

    @Test
    @DisplayName("TC-ERN-005 · IFSC format")
    void ifsc() {
        expectError(bank(newApprovedLibrary("Bank IFSC " + RUN), "Test Owner", "SBIN001234", "123456789012"), 400, "IFSC must look like SBIN0001234");
    }

    @Test
    @DisplayName("TC-ERN-006 · Holder name empty")
    void holder() {
        expectError(bank(newApprovedLibrary("Bank Holder " + RUN), "", "SBIN0001234", "123456789012"), 400, "account holder's name");
    }

    // ---------------------------------------------------------------- insights & home

    @Test
    @DisplayName("TC-INS-001 · Insights count the bookings")
    void insights() {
        OwnerLib ol = newApprovedLibrary("Insights " + RUN);
        book(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "EVENING", null);
        Res r = get("/api/owner/insights", ol.owner().token());
        expectStatus(r, 200);
        assertTrue(r.body().path("bySlot").size() > 0);
        assertEquals(1, r.body().path("uniqueStudents").asLong());
    }

    @Test
    @DisplayName("TC-INS-002 · Insights with no bookings (no errors)")
    void insightsEmpty() {
        Res r = get("/api/owner/insights", newApprovedLibrary("Insights Empty " + RUN).owner().token());
        expectStatus(r, 200);
        assertFalse(r.raw().contains("NaN"));
    }

    @Test
    @DisplayName("TC-OHM-001 · New owner home has no library yet")
    void newOwnerHome() {
        Res r = get("/api/owner/stats", newOwner().token());
        expectStatus(r, 200);
        assertEquals(0, r.body().path("libraries").asLong());
    }

    @Test
    @DisplayName("TC-OHM-003 · Home stats: bookings today, checked in now")
    void homeStats() {
        OwnerLib ol = newApprovedLibrary("Home Stats " + RUN);
        JsonNode a = todayBooking(ol, newStudent(), 0);
        todayBooking(ol, newStudent(), 1);
        expectStatus(ownerAction(ol, a.path("code").asText(), "check-in"), 200);
        Res r = get("/api/owner/stats", ol.owner().token());
        expectStatus(r, 200);
        assertEquals(2, r.body().path("bookingsToday").asLong());
        assertEquals(1, r.body().path("checkedInNow").asLong());
        assertEquals(10, r.body().path("totalSeats").asLong());
    }

    // ---------------------------------------------------------------- reviews

    @Test
    @DisplayName("TC-ORV-001 / TC-ORV-002 · Owner sees reviews and replies")
    void reply() {
        OwnerLib ol = newApprovedLibrary("Reply " + RUN);
        Account s = newStudent();
        JsonNode b = todayBooking(ol, s, 0);
        expectStatus(ownerAction(ol, b.path("code").asText(), "check-in"), 200);
        expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/review", map("rating", 3, "text", "AC was off"), s.token()), 200);
        Res mine = get("/api/owner/reviews", ol.owner().token());
        expectStatus(mine, 200);
        String id = mine.body().get(0).path("id").asText();
        expectStatus(post("/api/owner/reviews/" + id + "/reply", map("text", "Thanks, fixed the AC"), ol.owner().token()), 200);
        assertTrue(get("/api/libraries/" + ol.libraryId() + "/reviews", null).raw().contains("Thanks, fixed the AC"));
        expectStatus(post("/api/owner/reviews/" + id + "/reply", map("text", ""), ol.owner().token()), 400);
    }

    @Test
    @DisplayName("TC-ORV-004 · Replying to another library's review is refused")
    void replyOthers() {
        OwnerLib ol = newApprovedLibrary("Reply Own " + RUN);
        Account s = newStudent();
        JsonNode b = todayBooking(ol, s, 0);
        expectStatus(ownerAction(ol, b.path("code").asText(), "check-in"), 200);
        expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/review", map("rating", 5, "text", "Good"), s.token()), 200);
        String id = get("/api/owner/reviews", ol.owner().token()).body().get(0).path("id").asText();
        OwnerLib other = newApprovedLibrary("Reply Other " + RUN);
        expectError(post("/api/owner/reviews/" + id + "/reply", map("text", "Not mine"), other.owner().token()), 403, "not about your library");
    }
}
