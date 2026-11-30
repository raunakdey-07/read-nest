package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("B5 · Wallet, cancel & refunds (WAL, CAN)")
class B5_WalletCancelTest extends ApiTestBase {

    private static final String[] SLOTS = {"MORNING", "AFTERNOON", "EVENING"};
    private static final int[] STARTS = {6, 12, 17};
    private static final int[] ENDS = {12, 17, 22};

    /** A slot today that starts between minHours and maxHours from now, or the test is skipped. */
    private static String slotStartingIn(double minHours, double maxHours) {
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < SLOTS.length; i++) {
            double left = ChronoUnit.MINUTES.between(now, now.toLocalDate().atTime(STARTS[i], 0)) / 60.0;
            if (left >= minHours + 0.05 && left < maxHours - 0.05) return SLOTS[i];
        }
        assumeTrue(false, "Skipped: no slot today starts " + minHours + "-" + maxHours + " hours from now. Try at another time of day.");
        return null;
    }

    /** A slot that has started today and not ended, or the test is skipped. */
    private static String slotStartedToday() {
        int h = LocalTime.now().getHour();
        for (int i = 0; i < SLOTS.length; i++) if (h >= STARTS[i] && h < ENDS[i]) return SLOTS[i];
        assumeTrue(false, "Skipped: no slot is running right now (before 06:00 or after 22:00).");
        return null;
    }

    private JsonNode cancel(Account s, JsonNode booking) {
        Res r = post("/api/bookings/" + booking.path("id").asLong() + "/cancel", null, s.token());
        expectStatus(r, 200);
        return r.body();
    }

    // ---------------------------------------------------------------- wallet

    @Test
    @DisplayName("TC-WAL-001 · Wallet starts at zero with no transactions")
    void walletPage() {
        Res r = get("/api/consumer/wallet", newStudent().token());
        expectStatus(r, 200);
        assertEquals(0, r.body().path("balance").asInt());
        assertEquals(0, r.body().path("transactions").size());
    }

    @Test
    @DisplayName("TC-WAL-002 · Top up without Razorpay")
    void topUpWorks() {
        Account s = newStudent();
        topUp(s, 500);
        Res r = get("/api/consumer/wallet", s.token());
        assertEquals(500, r.body().path("balance").asInt());
        assertEquals(1, r.body().path("transactions").size());
    }

    @Test
    @DisplayName("TC-WAL-005 · Top up below Rs 10 is refused")
    void belowTen() {
        expectError(post("/api/consumer/wallet/topup", map("amount", 9), newStudent().token()), 400, "Add between");
    }

    @Test
    @DisplayName("TC-WAL-006 · Top up of exactly Rs 10 works")
    void exactlyTen() {
        Account s = newStudent();
        topUp(s, 10);
        assertEquals(10, walletBalance(s));
    }

    @Test
    @DisplayName("TC-WAL-007 · Top up of exactly Rs 10,000 works")
    void exactlyTenThousand() {
        Account s = newStudent();
        topUp(s, 10000);
        assertEquals(10000, walletBalance(s));
    }

    @Test
    @DisplayName("TC-WAL-008 · Top up above Rs 10,000 is refused")
    void aboveTenThousand() {
        expectError(post("/api/consumer/wallet/topup", map("amount", 10001), newStudent().token()), 400, "Add between");
    }

    @Test
    @DisplayName("TC-WAL-009 · Wallet cannot hold more than Rs 50,000")
    void walletLimit() {
        Account s = newStudent();
        for (int i = 0; i < 5; i++) topUp(s, 10000);
        expectError(post("/api/consumer/wallet/topup", map("amount", 10), s.token()), 400, "Wallet can hold at most");
        assertEquals(50000, walletBalance(s));
    }

    @Test
    @DisplayName("TC-WAL-010 · Negative or text amount is refused")
    void badAmount() {
        Account s = newStudent();
        expectStatus(post("/api/consumer/wallet/topup", map("amount", -100), s.token()), 400);
        expectStatus(post("/api/consumer/wallet/topup", "{\"amount\":\"abc\"}", s.token()), 400);
        assertEquals(0, walletBalance(s));
    }

    // ---------------------------------------------------------------- cancel

    @Test
    @DisplayName("TC-CAN-001 · Cancel 6+ hours before: 100% back to the wallet (cashback returned), seat freed")
    void cancelFullRefund() {
        Account s = newStudent();
        topUp(s, 1000);
        JsonNode b = bookAnywhere(s, "WALLET");
        int amount = b.path("amount").asInt();
        int cb = cashback(amount);
        JsonNode res = cancel(s, b);
        assertEquals(100, res.path("refundPercent").asInt());
        assertEquals(amount - cb, res.path("refundAmount").asInt(), "refund minus the cashback already given");
        assertEquals("CANCELLED", res.path("booking").path("status").asText());
        assertEquals(1000, walletBalance(s));
    }

    @Test
    @DisplayName("TC-CAN-002 · Cancel 2-6 hours before: 50% back (time-of-day dependent)")
    void cancelHalfRefund() {
        String slot = slotStartingIn(2, 6);
        OwnerLib ol = newApprovedLibrary("Half Refund " + RUN);
        Account s = newStudent();
        topUp(s, 1000);
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), slot, "WALLET");
        JsonNode res = cancel(s, b);
        assertEquals(50, res.path("refundPercent").asInt());
        assertEquals(1000 - b.path("amount").asInt() + b.path("amount").asInt() / 2, walletBalance(s));
    }

    @Test
    @DisplayName("TC-CAN-003 · Cancel after the slot started: no refund (time-of-day dependent)")
    void cancelNoRefund() {
        String slot = slotStartedToday();
        OwnerLib ol = newApprovedLibrary("No Refund " + RUN);
        Account s = newStudent();
        topUp(s, 1000);
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), slot, "WALLET");
        JsonNode res = cancel(s, b);
        assertEquals(0, res.path("refundPercent").asInt());
        int amount = b.path("amount").asInt();
        assertEquals(1000 - amount + cashback(amount), walletBalance(s), "no refund; the cashback for paying stays");
    }

    @Test
    @DisplayName("TC-CAN-005 · Cancel a started 7-day pass: unused days refunded")
    void cancelStartedPass() {
        String slot = slotStartedToday();
        OwnerLib ol = newApprovedLibrary("Pass Refund " + RUN);
        Account s = newStudent();
        topUp(s, 5000);
        Res r = post("/api/bookings", bookingBody(ol.libraryId(), ownerSeatIds(ol).get(1), date(0), slot, "WALLET", 7, null), s.token());
        expectStatus(r, 200);
        JsonNode res = cancel(s, r.body());
        assertEquals(6 * 100 / 7, res.path("refundPercent").asInt());   // 6 unused days of 7
    }

    @Test
    @DisplayName("TC-CAN-006 · Cancel an unpaid desk booking: nothing to refund")
    void cancelUnpaid() {
        Account s = newStudent();
        JsonNode res = cancel(s, bookAnywhere(s, "PAY_AT_LIBRARY"));
        assertEquals(0, res.path("refundAmount").asInt());
        assertEquals(0, walletBalance(s));
    }

    @Test
    @DisplayName("TC-CAN-008 · A checked-in booking cannot be cancelled")
    void cancelCheckedIn() {
        slotStartedToday();
        OwnerLib ol = newApprovedLibrary("Checked In Cancel " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), "EVENING", null);
        expectStatus(post("/api/owner/bookings/" + b.path("code").asText() + "/check-in", null, ol.owner().token()), 200);
        expectError(post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token()), 400, "Only upcoming bookings can be cancelled");
    }

    @Test
    @DisplayName("TC-CAN-009 · Cancelling twice refunds only once")
    void cancelTwice() {
        Account s = newStudent();
        topUp(s, 1000);
        JsonNode b = bookAnywhere(s, "WALLET");
        cancel(s, b);
        expectError(post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token()), 400, "Only upcoming bookings can be cancelled");
        assertEquals(1000, walletBalance(s));
    }

    @Test
    @DisplayName("TC-CAN-010 · A cancelled seat can be booked again")
    void seatFreed() {
        Account a = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        long seat = freeSeat(lib, d, "AFTERNOON", "STANDARD");
        JsonNode b = book(a, lib, seat, d, "AFTERNOON", null);
        cancel(a, b);
        boolean free = false;
        for (JsonNode s : seats(lib, d, "AFTERNOON", 1)) if (s.path("id").asLong() == seat) free = !s.path("booked").asBoolean();
        assertTrue(free, "seat shows free again");
        book(newStudent(), lib, seat, d, "AFTERNOON", null);
    }

    @Test
    @DisplayName("TC-CAN-001 · Cancelled booking is no longer counted as upcoming")
    void cancelledStatus() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        cancel(s, b);
        JsonNode mine = get("/api/bookings/mine", s.token()).body().get(0);
        assertEquals("CANCELLED", mine.path("status").asText());
        assertFalse(mine.path("paid").asBoolean());
    }
}
