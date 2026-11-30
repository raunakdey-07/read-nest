package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@DisplayName("B2 · Seat booking & prices (BKG, TKT)")
class B2_BookingTest extends ApiTestBase {

    private long silentShelf() {
        return sampleLibrary(SILENT_SHELF).path("id").asLong();
    }

    private Res quote(Account s, long lib, long seat, String date, String slot, int days) {
        return post("/api/bookings/quote", bookingBody(lib, seat, date, slot, null, days, null), s.token());
    }

    private static String nextDayOfWeek(DayOfWeek dow) {
        LocalDate d = LocalDate.now().plusDays(2);
        while (d.getDayOfWeek() != dow) d = d.plusDays(1);
        return d.toString();
    }

    @Test
    @DisplayName("TC-BKG-003 · Seat map shows free and booked seats")
    void seatMap() {
        Account a = newStudent();
        long lib = silentShelf();
        String d = nextDate();
        long seat = freeSeat(lib, d, "MORNING", "STANDARD");
        book(a, lib, seat, d, "MORNING", "PAY_AT_LIBRARY");
        boolean seen = false;
        for (JsonNode s : seats(lib, d, "MORNING", 1)) {
            if (s.path("id").asLong() == seat) {
                assertTrue(s.path("booked").asBoolean(), "booked seat shows as booked");
                seen = true;
            }
        }
        assertTrue(seen);
    }

    @Test
    @DisplayName("TC-BKG-004 · A taken seat cannot be booked")
    void takenSeat() {
        Account a = newStudent(), b = newStudent();
        long lib = silentShelf();
        String d = nextDate();
        long seat = freeSeat(lib, d, "EVENING", "STANDARD");
        book(a, lib, seat, d, "EVENING", "PAY_AT_LIBRARY");
        expectStatus(tryBook(b, lib, seat, d, "EVENING", "PAY_AT_LIBRARY"), 409);
    }

    @Test
    @DisplayName("TC-BKG-005 · Book 1 day, pay at the library")
    void bookOneDay() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, "PAY_AT_LIBRARY");
        assertEquals("CONFIRMED", b.path("status").asText());
        assertEquals("PAY_AT_LIBRARY", b.path("paymentMode").asText());
        assertFalse(b.path("paid").asBoolean());
        assertTrue(b.path("code").asText().startsWith("RN"), "booking code starts with RN");
        assertEquals(1, b.path("days").asInt());
    }

    @Test
    @DisplayName("TC-BKG-006 · Book a 7-day pass")
    void weekPass() {
        Account s = newStudent();
        long lib = silentShelf();
        String d = nextDate();
        long seat = freeSeat(lib, d, "AFTERNOON", "STANDARD", 7);
        Res r = post("/api/bookings", bookingBody(lib, seat, d, "AFTERNOON", "PAY_AT_LIBRARY", 7, null), s.token());
        expectStatus(r, 200);
        assertEquals(7, r.body().path("days").asInt());
        assertEquals(LocalDate.parse(d).plusDays(6).toString(), r.body().path("endDate").asText());
    }

    @Test
    @DisplayName("TC-BKG-007 · Book a 30-day pass")
    void monthPass() {
        Account s = newStudent();
        long lib = sampleLibrary(NIGHT_OWL).path("id").asLong();
        String d = date(1);
        long seat = freeSeat(lib, d, "FULL_DAY", "STANDARD", 30);
        Res r = post("/api/bookings", bookingBody(lib, seat, d, "FULL_DAY", "PAY_AT_LIBRARY", 30, null), s.token());
        expectStatus(r, 200);
        assertEquals(30, r.body().path("days").asInt());
    }

    @Test
    @DisplayName("TC-BKG-008 · Plan length other than 1, 7 or 30 days is refused")
    void badPlan() {
        Account s = newStudent();
        long lib = silentShelf();
        String d = nextDate();
        Res r = post("/api/bookings", bookingBody(lib, freeSeat(lib, d, "MORNING", null), d, "MORNING", null, 3, null), s.token());
        expectError(r, 400, "Choose 1 day, a 7-day pass or a 30-day pass");
    }

    @Test
    @DisplayName("TC-BKG-009 · Full day = hourly x 16 h with 20% off")
    void fullDayPrice() {
        OwnerLib ol = newApprovedLibrary("Full Day Price " + RUN);   // Rs 40/h, multiplier 1.0
        Account s = newStudent();
        String d = nextDayOfWeek(DayOfWeek.WEDNESDAY);
        long seat = ownerSeatIds(ol).get(0);
        Res q = quote(s, ol.libraryId(), seat, d, "FULL_DAY", 1);
        expectStatus(q, 200);
        assertEquals(512, q.body().path("total").asInt());   // 40 x 16 x 0.8
    }

    @Test
    @DisplayName("TC-BKG-010 · Seat-type multiplier changes the price")
    void seatMultiplier() {
        OwnerLib ol = newApprovedLibrary("Multiplier " + RUN);
        Account s = newStudent();
        List<Long> seatIds = ownerSeatIds(ol);
        expectStatus(patch("/api/owner/seats/" + seatIds.get(1), map("type", "POWER", "priceMultiplier", 1.5), ol.owner().token()), 200);
        String d = nextDayOfWeek(DayOfWeek.TUESDAY);
        int normal = quote(s, ol.libraryId(), seatIds.get(0), d, "MORNING", 1).body().path("total").asInt();
        int power = quote(s, ol.libraryId(), seatIds.get(1), d, "MORNING", 1).body().path("total").asInt();
        assertEquals(240, normal);   // 40 x 6 h
        assertEquals(360, power);    // x 1.5
    }

    @Test
    @DisplayName("TC-BKG-011 · Peak slot surcharge")
    void peakPrice() {
        OwnerLib ol = newApprovedLibrary("Peak " + RUN);
        Map<String, Object> body = libraryBody("Peak " + RUN);
        body.put("peakSlot", "EVENING");
        body.put("peakPercent", 20);
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 200);
        Account s = newStudent();
        String d = nextDayOfWeek(DayOfWeek.THURSDAY);
        long seat = ownerSeatIds(ol).get(0);
        assertEquals(240, quote(s, ol.libraryId(), seat, d, "EVENING", 1).body().path("total").asInt());   // 40 x 5 x 1.2
        assertEquals(240, quote(s, ol.libraryId(), seat, d, "MORNING", 1).body().path("total").asInt());   // 40 x 6, no peak
    }

    @Test
    @DisplayName("TC-BKG-012 · Weekend surcharge")
    void weekendPrice() {
        OwnerLib ol = newApprovedLibrary("Weekend " + RUN);
        Map<String, Object> body = libraryBody("Weekend " + RUN);
        body.put("weekendPercent", 10);
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 200);
        Account s = newStudent();
        long seat = ownerSeatIds(ol).get(0);
        int saturday = quote(s, ol.libraryId(), seat, nextDayOfWeek(DayOfWeek.SATURDAY), "MORNING", 1).body().path("total").asInt();
        int monday = quote(s, ol.libraryId(), seat, nextDayOfWeek(DayOfWeek.MONDAY), "MORNING", 1).body().path("total").asInt();
        assertEquals(264, saturday);   // 240 x 1.1
        assertEquals(240, monday);
    }

    @Test
    @DisplayName("TC-BKG-013 · Booking a past date is refused")
    void pastDate() {
        Account s = newStudent();
        long lib = silentShelf();
        long seat = freeSeat(lib, nextDate(), "MORNING", null);
        expectError(tryBook(s, lib, seat, date(-1), "MORNING", null), 400, "You can't book a past date");
    }

    @Test
    @DisplayName("TC-BKG-014 · Booking more than 30 days ahead is refused")
    void tooFarAhead() {
        Account s = newStudent();
        long lib = silentShelf();
        long seat = freeSeat(lib, nextDate(), "MORNING", null);
        expectError(tryBook(s, lib, seat, date(31), "MORNING", null), 400, "up to 30 days ahead");
    }

    @Test
    @DisplayName("TC-BKG-015 · Booking exactly 30 days ahead is allowed")
    void thirtyDaysAhead() {
        Account s = newStudent();
        long lib = silentShelf();
        String d = date(30);
        expectStatus(tryBook(s, lib, freeSeat(lib, d, "EVENING", null), d, "EVENING", null), 200);
    }

    @Test
    @DisplayName("TC-BKG-016 · A slot that is already over today is refused")
    void slotOver() {
        assumeTrue(LocalTime.now().getHour() >= 12, "Skipped: run after 12:00 so the Morning slot is over");
        Account s = newStudent();
        long lib = silentShelf();
        long seat = freeSeat(lib, nextDate(), "MORNING", null);
        expectError(tryBook(s, lib, seat, date(0), "MORNING", null), 400, "already over for today");
    }

    @Test
    @DisplayName("TC-BKG-017 · Booking on a closed date is refused")
    void closedDate() {
        OwnerLib ol = newApprovedLibrary("Closed Date " + RUN);
        String d = date(6);
        expectStatus(post("/api/owner/libraries/" + ol.libraryId() + "/closures", map("date", d, "reason", "Holi"), ol.owner().token()), 200);
        Account s = newStudent();
        Res r = tryBook(s, ol.libraryId(), ownerSeatIds(ol).get(0), d, "MORNING", null);
        expectError(r, 400, "is closed on " + d);
        Res pass = post("/api/bookings", bookingBody(ol.libraryId(), ownerSeatIds(ol).get(0), date(3), "MORNING", null, 7, null), s.token());
        expectError(pass, 400, "is closed on " + d);
    }

    @Test
    @DisplayName("TC-BKG-018 · A library with no seats cannot be approved / booked")
    void noSeats() {
        OwnerLib ol = newPendingLibrary("No Seats " + RUN);
        expectError(post("/api/admin/libraries/" + ol.libraryId() + "/approve", null, adminToken()), 400, "has no seats yet");
    }

    @Test
    @DisplayName("TC-BKG-019 · Suspended library does not accept bookings")
    void suspended() {
        OwnerLib ol = newApprovedLibrary("Suspended " + RUN);
        long seat = ownerSeatIds(ol).get(0);
        expectStatus(post("/api/admin/libraries/" + ol.libraryId() + "/suspend", null, adminToken()), 200);
        Res r = tryBook(newStudent(), ol.libraryId(), seat, nextDate(), "MORNING", null);
        expectStatus(r, 400);
        assertTrue(r.msg().contains("not accepting bookings") || r.msg().contains("not found"), r.msg());
    }

    @Test
    @DisplayName("TC-BKG-020 · Inactive seat cannot be booked")
    void inactiveSeat() {
        OwnerLib ol = newApprovedLibrary("Inactive Seat " + RUN);
        long seat = ownerSeatIds(ol).get(2);
        expectStatus(patch("/api/owner/seats/" + seat, map("active", false), ol.owner().token()), 200);
        expectError(tryBook(newStudent(), ol.libraryId(), seat, nextDate(), "MORNING", null), 400, "This seat is not available");
    }

    @Test
    @DisplayName("TC-BKG-021 · Seat from another library is refused")
    void seatOtherLibrary() {
        long other = sampleLibrary(READING_ROOM).path("id").asLong();
        String d = nextDate();
        long seatOfOther = freeSeat(other, d, "MORNING", null);
        Res r = tryBook(newStudent(), silentShelf(), seatOfOther, d, "MORNING", null);
        expectStatusIn(r, 403, 404);
    }

    @Test
    @DisplayName("TC-BKG-022 · Morning and Evening on the same seat both work")
    void morningAndEvening() {
        long lib = silentShelf();
        String d = nextDate();
        long seat = freeSeat(lib, d, "FULL_DAY", "STANDARD");
        book(newStudent(), lib, seat, d, "MORNING", null);
        book(newStudent(), lib, seat, d, "EVENING", null);
    }

    @Test
    @DisplayName("TC-BKG-023 · Full day clashes with any slot on that seat")
    void fullDayClash() {
        long lib = silentShelf();
        String d = nextDate();
        long seat = freeSeat(lib, d, "FULL_DAY", "STANDARD");
        book(newStudent(), lib, seat, d, "AFTERNOON", null);
        expectStatus(tryBook(newStudent(), lib, seat, d, "FULL_DAY", null), 409);
    }

    @Test
    @DisplayName("TC-BKG-024 · 7-day pass clashes with a single day inside it")
    void passClash() {
        long lib = silentShelf();
        String start = date(10);
        long seat = freeSeat(lib, start, "EVENING", "STANDARD", 7);
        book(newStudent(), lib, seat, date(12), "EVENING", null);
        Res r = post("/api/bookings", bookingBody(lib, seat, start, "EVENING", null, 7, null), newStudent().token());
        expectError(r, 409, "taken on some of those days");
    }

    @Test
    @DisplayName("TC-BKG-025 · Booked amount equals the quote")
    void quoteMatches() {
        Account s = newStudent();
        long lib = silentShelf();
        String d = nextDate();
        long seat = freeSeat(lib, d, "AFTERNOON", null);
        int quoted = quote(s, lib, seat, d, "AFTERNOON", 1).body().path("total").asInt();
        JsonNode b = book(s, lib, seat, d, "AFTERNOON", null);
        assertEquals(quoted, b.path("amount").asInt());
    }

    @Test
    @DisplayName("TC-BKG-027 · Sending the same booking twice creates only one")
    void doubleConfirm() {
        Account s = newStudent();
        long lib = silentShelf();
        String d = nextDate();
        long seat = freeSeat(lib, d, "MORNING", null);
        expectStatus(tryBook(s, lib, seat, d, "MORNING", null), 200);
        expectStatus(tryBook(s, lib, seat, d, "MORNING", null), 409);
    }

    @Test
    @DisplayName("TC-TKT-001 · My bookings lists my bookings")
    void myBookings() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        Res mine = get("/api/bookings/mine", s.token());
        expectStatus(mine, 200);
        assertEquals(1, mine.body().size());
        assertEquals(b.path("code").asText(), mine.body().get(0).path("code").asText());
    }

    @Test
    @DisplayName("TC-TKT-002 · New student has no bookings")
    void noBookings() {
        Res mine = get("/api/bookings/mine", newStudent().token());
        expectStatus(mine, 200);
        assertEquals(0, mine.body().size());
    }

    @Test
    @DisplayName("TC-TKT-008 · Another student's booking is not in my list and cannot be cancelled")
    void otherStudentsTicket() {
        Account a = newStudent(), b = newStudent();
        JsonNode booking = bookAnywhere(a, null);
        assertFalse(get("/api/bookings/mine", b.token()).raw().contains(booking.path("code").asText()));
        expectStatus(post("/api/bookings/" + booking.path("id").asLong() + "/cancel", null, b.token()), 404);
    }
}
