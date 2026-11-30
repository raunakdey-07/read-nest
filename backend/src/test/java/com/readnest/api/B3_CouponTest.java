package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("B3 · Coupons while booking (CPN)")
class B3_CouponTest extends ApiTestBase {

    private static String weekday() {
        LocalDate d = LocalDate.now().plusDays(3);
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) d = d.plusDays(1);
        return d.toString();
    }

    private Res quote(Account s, long lib, long seat, String date, String slot, String coupon) {
        return post("/api/bookings/quote", bookingBody(lib, seat, date, slot, null, 1, coupon), s.token());
    }

    private Res createCoupon(OwnerLib ol, String code, int percent, int max, int min, String validUntil, boolean active) {
        return post("/api/owner/offers", map("code", code, "title", "Test offer", "percent", percent, "maxDiscount", max,
                "minAmount", min, "validUntil", validUntil, "active", active), ol.owner().token());
    }

    @Test
    @DisplayName("TC-CPN-001 · Apply a valid coupon")
    void validCoupon() {
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();   // FIRST10 = 10%
        String d = nextDate();
        long seat = freeSeat(lib, d, "MORNING", "STANDARD");
        Res plain = quote(s, lib, seat, d, "MORNING", null);
        Res q = quote(s, lib, seat, d, "MORNING", "FIRST10");
        expectStatus(q, 200);
        int gross = plain.body().path("total").asInt();
        assertEquals(Math.min(100, gross * 10 / 100), q.body().path("couponDiscount").asInt(), 1);
        assertEquals(gross - q.body().path("couponDiscount").asInt(), q.body().path("total").asInt());
        JsonNode b = post("/api/bookings", bookingBody(lib, seat, d, "MORNING", null, 1, "FIRST10"), s.token()).body();
        assertEquals("FIRST10", b.path("couponCode").asText());
        assertEquals(q.body().path("total").asInt(), b.path("amount").asInt());
    }

    @Test
    @DisplayName("TC-CPN-002 · Coupon code in lower case works")
    void lowerCase() {
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        Res q = quote(s, lib, freeSeat(lib, d, "MORNING", null), d, "MORNING", "first10");
        expectStatus(q, 200);
        assertTrue(q.body().path("couponDiscount").asInt() > 0, q.raw());
    }

    @Test
    @DisplayName("TC-CPN-003 · Wrong coupon code")
    void wrongCode() {
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        long seat = freeSeat(lib, d, "MORNING", null);
        Res q = quote(s, lib, seat, d, "MORNING", "NOPE99");
        assertEquals("This coupon code is not valid here", q.body().path("couponError").asText());
        assertEquals(0, q.body().path("couponDiscount").asInt());
        expectError(post("/api/bookings", bookingBody(lib, seat, d, "MORNING", null, 1, "NOPE99"), s.token()), 400, "not valid here");
    }

    @Test
    @DisplayName("TC-CPN-004 · Coupon from another library is not valid")
    void otherLibrary() {
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();   // EXAM20 belongs to other libraries
        String d = nextDate();
        Res q = quote(s, lib, freeSeat(lib, d, "MORNING", null), d, "MORNING", "EXAM20");
        assertEquals("This coupon code is not valid here", q.body().path("couponError").asText());
    }

    @Test
    @DisplayName("TC-CPN-005 · Expired coupon")
    void expired() {
        OwnerLib ol = newApprovedLibrary("Coupon Expired " + RUN);
        expectStatus(createCoupon(ol, "OLD10", 10, 0, 0, date(-1), true), 200);
        Res q = quote(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), weekday(), "MORNING", "OLD10");
        assertEquals("This coupon has expired", q.body().path("couponError").asText());
    }

    @Test
    @DisplayName("TC-CPN-006 · Switched-off coupon")
    void inactive() {
        OwnerLib ol = newApprovedLibrary("Coupon Off " + RUN);
        expectStatus(createCoupon(ol, "OFF10", 10, 0, 0, "", false), 200);
        Res q = quote(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), weekday(), "MORNING", "OFF10");
        assertEquals("This coupon code is not valid here", q.body().path("couponError").asText());
    }

    @Test
    @DisplayName("TC-CPN-007 · Below the minimum booking amount")
    void belowMinimum() {
        OwnerLib ol = newApprovedLibrary("Coupon Min " + RUN);
        expectStatus(createCoupon(ol, "BIG500", 10, 0, 500, "", true), 200);
        Res q = quote(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), weekday(), "MORNING", "BIG500");   // Rs 240
        assertTrue(q.body().path("couponError").asText().startsWith("Minimum booking amount for this coupon is"), q.raw());
    }

    @Test
    @DisplayName("TC-CPN-008 · Discount is capped at the coupon's maximum")
    void maxCap() {
        OwnerLib ol = newApprovedLibrary("Coupon Cap " + RUN);
        expectStatus(createCoupon(ol, "HALF", 50, 100, 0, "", true), 200);
        Res q = quote(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), weekday(), "FULL_DAY", "HALF");   // Rs 512
        assertEquals(100, q.body().path("couponDiscount").asInt());
        assertEquals(412, q.body().path("total").asInt());
    }

    @Test
    @DisplayName("TC-CPN-009 · Coupon use count goes up after a booking")
    void usedCount() {
        OwnerLib ol = newApprovedLibrary("Coupon Count " + RUN);
        expectStatus(createCoupon(ol, "COUNT5", 5, 0, 0, "", true), 200);
        Account s = newStudent();
        expectStatus(post("/api/bookings", bookingBody(ol.libraryId(), ownerSeatIds(ol).get(0), weekday(), "MORNING", null, 1, "COUNT5"), s.token()), 200);
        Res mine = get("/api/owner/offers", ol.owner().token());
        assertEquals(1, mine.body().get(0).path("usedCount").asInt());
    }

    @Test
    @DisplayName("TC-CPN-010 · Without a coupon the full price is charged")
    void noCoupon() {
        OwnerLib ol = newApprovedLibrary("Coupon None " + RUN);
        Res q = quote(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), weekday(), "MORNING", "");
        assertEquals(240, q.body().path("total").asInt());
        assertEquals(0, q.body().path("couponDiscount").asInt());
    }
}
