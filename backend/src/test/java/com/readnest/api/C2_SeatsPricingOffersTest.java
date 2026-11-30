package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("C2 · Seats, pricing, closures & offers (SEA, PRC, CLS, OFR)")
class C2_SeatsPricingOffersTest extends ApiTestBase {

    private Res generate(OwnerLib ol, String rowStart, int rows, int cols) {
        return post("/api/owner/libraries/" + ol.libraryId() + "/seats/generate",
                map("rowStart", rowStart, "rows", rows, "cols", cols, "type", "STANDARD", "priceMultiplier", 1.0, "zone", "Silent hall"),
                ol.owner().token());
    }

    private JsonNode seatById(OwnerLib ol, long id) {
        for (JsonNode s : get("/api/owner/libraries/" + ol.libraryId() + "/seats", ol.owner().token()).body()) {
            if (s.path("id").asLong() == id) return s;
        }
        return null;
    }

    // ---------------------------------------------------------------- seats

    @Test
    @DisplayName("TC-SEA-001 · Generate seats (4 rows x 6 = 24 seats)")
    void generateSeats() {
        OwnerLib ol = newPendingLibrary("Seat Gen " + RUN);
        Res r = generate(ol, "A", 4, 6);
        expectStatus(r, 200);
        assertEquals(24, r.body().size());
        assertTrue(r.raw().contains("\"A1\"") && r.raw().contains("\"D6\""));
        assertEquals("Silent hall", r.body().get(0).path("zone").asText());
    }

    @Test
    @DisplayName("TC-SEA-002 · Rows and seats per row must be 1-20")
    void generateLimits() {
        OwnerLib ol = newPendingLibrary("Seat Limits " + RUN);
        expectStatus(generate(ol, "A", 21, 5), 400);
        expectStatus(generate(ol, "A", 2, 0), 400);
    }

    @Test
    @DisplayName("TC-SEA-003 · First row must be a letter")
    void rowLetter() {
        expectStatus(generate(newPendingLibrary("Seat Letter " + RUN), "1", 2, 2), 400);
    }

    @Test
    @DisplayName("TC-SEA-004 · Bulk edit several seats")
    void bulkEdit() {
        OwnerLib ol = newApprovedLibrary("Bulk " + RUN);
        List<Long> ids = ownerSeatIds(ol).subList(0, 4);
        Res r = post("/api/owner/libraries/" + ol.libraryId() + "/seats/bulk",
                map("seatIds", ids, "type", "POWER", "priceMultiplier", 1.5, "zone", "Power desks", "active", null), ol.owner().token());
        expectStatus(r, 200);
        for (long id : ids) {
            JsonNode s = seatById(ol, id);
            assertEquals("POWER", s.path("type").asText());
            assertEquals(1.5, s.path("priceMultiplier").asDouble(), 0.001);
            assertEquals("Power desks", s.path("zone").asText());
        }
    }

    @Test
    @DisplayName("TC-SEA-005 · Price multiplier must be 0.5-3.0")
    void multiplierLimits() {
        OwnerLib ol = newApprovedLibrary("Multiplier Limits " + RUN);
        long id = ownerSeatIds(ol).get(0);
        expectStatus(patch("/api/owner/seats/" + id, map("priceMultiplier", 0.4), ol.owner().token()), 400);
        expectStatus(patch("/api/owner/seats/" + id, map("priceMultiplier", 3.1), ol.owner().token()), 400);
    }

    @Test
    @DisplayName("TC-SEA-006 · Switch a seat off")
    void deactivate() {
        OwnerLib ol = newApprovedLibrary("Seat Off " + RUN);
        long id = ownerSeatIds(ol).get(0);
        expectStatus(patch("/api/owner/seats/" + id, map("active", false), ol.owner().token()), 200);
        assertFalse(seatById(ol, id).path("active").asBoolean());
        for (JsonNode s : seats(ol.libraryId(), nextDate(), "MORNING", 1)) {
            if (s.path("id").asLong() == id) assertFalse(s.path("active").asBoolean());
        }
    }

    @Test
    @DisplayName("TC-SEA-007 · Delete seats with no bookings")
    void deleteUnused() {
        OwnerLib ol = newApprovedLibrary("Seat Delete " + RUN);
        long id = ownerSeatIds(ol).get(9);
        Res r = post("/api/owner/libraries/" + ol.libraryId() + "/seats/delete", map("seatIds", List.of(id)), ol.owner().token());
        expectStatus(r, 200);
        assertEquals(9, ownerSeatIds(ol).size());
    }

    @Test
    @DisplayName("TC-SEA-008 · A seat with bookings is switched off instead of deleted")
    void deleteBooked() {
        OwnerLib ol = newApprovedLibrary("Seat Booked " + RUN);
        long id = ownerSeatIds(ol).get(0);
        JsonNode b = book(newStudent(), ol.libraryId(), id, nextDate(), "MORNING", null);
        expectStatus(post("/api/owner/libraries/" + ol.libraryId() + "/seats/delete", map("seatIds", List.of(id)), ol.owner().token()), 200);
        JsonNode s = seatById(ol, id);
        assertTrue(s != null, "seat still exists");
        assertFalse(s.path("active").asBoolean(), "and is switched off");
        assertEquals("CONFIRMED", get("/api/owner/bookings?date=" + b.path("date").asText(), ol.owner().token()).body().get(0).path("status").asText());
    }

    @Test
    @DisplayName("TC-SEA-009 · Women-only seat type")
    void womenSeat() {
        OwnerLib ol = newApprovedLibrary("Women Seat " + RUN);
        long id = ownerSeatIds(ol).get(0);
        expectStatus(patch("/api/owner/seats/" + id, map("type", "WOMEN"), ol.owner().token()), 200);
        assertEquals("WOMEN", seatById(ol, id).path("type").asText());
    }

    @Test
    @DisplayName("TC-SEA-010 · Live occupancy shows booked seats")
    void occupancy() {
        OwnerLib ol = newApprovedLibrary("Occupancy " + RUN);
        String d = nextDate();
        long id = ownerSeatIds(ol).get(0);
        book(newStudent(), ol.libraryId(), id, d, "EVENING", null);
        Res r = get("/api/owner/libraries/" + ol.libraryId() + "/occupancy?date=" + d + "&slot=EVENING", ol.owner().token());
        expectStatus(r, 200);
        String status = null;
        for (JsonNode s : r.body()) if (s.path("id").asLong() == id) status = s.path("status").asText();
        assertEquals("BOOKED", status);
    }

    // ---------------------------------------------------------------- pricing

    @Test
    @DisplayName("TC-PRC-001 · Change the base price")
    void basePrice() {
        OwnerLib ol = newApprovedLibrary("Base Price " + RUN);
        Map<String, Object> body = libraryBody("Base Price " + RUN);
        body.put("pricePerHour", 50);
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 200);
        assertEquals(50, get("/api/libraries/" + ol.libraryId(), null).body().path("pricePerHour").asInt());
    }

    @Test
    @DisplayName("TC-PRC-005 · Peak and weekend extra must be 0-50%")
    void surchargeLimits() {
        OwnerLib ol = newApprovedLibrary("Surcharge " + RUN);
        Map<String, Object> body = libraryBody("Surcharge " + RUN);
        body.put("peakPercent", 51);
        body.put("peakSlot", "EVENING");
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 400);
        body.put("peakPercent", 0);
        body.put("weekendPercent", 51);
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 400);
    }

    @Test
    @DisplayName("TC-PRC-006 · Existing bookings keep their price")
    void oldBookingsKeepPrice() {
        OwnerLib ol = newApprovedLibrary("Keep Price " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", null);
        Map<String, Object> body = libraryBody("Keep Price " + RUN);
        body.put("pricePerHour", 99);
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 200);
        assertEquals(b.path("amount").asInt(), get("/api/bookings/mine", s.token()).body().get(0).path("amount").asInt());
    }

    // ---------------------------------------------------------------- closures

    private Res close(OwnerLib ol, String date, String reason) {
        return post("/api/owner/libraries/" + ol.libraryId() + "/closures", map("date", date, "reason", reason), ol.owner().token());
    }

    @Test
    @DisplayName("TC-CLS-001 · Add a closure")
    void addClosure() {
        OwnerLib ol = newApprovedLibrary("Closure " + RUN);
        Res r = close(ol, date(4), "Diwali");
        expectStatus(r, 200);
        assertEquals(date(4), r.body().path("date").asText());
    }

    @Test
    @DisplayName("TC-CLS-002 · Same date twice is refused")
    void sameDateTwice() {
        OwnerLib ol = newApprovedLibrary("Closure Twice " + RUN);
        expectStatus(close(ol, date(4), "Diwali"), 200);
        expectError(close(ol, date(4), "Diwali"), 409, "Already closed on");
    }

    @Test
    @DisplayName("TC-CLS-003 · Wrong date format is refused")
    void badFormat() {
        expectStatus(close(newApprovedLibrary("Closure Format " + RUN), "03-11-2026", "x"), 400);
    }

    @Test
    @DisplayName("TC-CLS-004 · Past date is refused")
    void pastClosure() {
        expectError(close(newApprovedLibrary("Closure Past " + RUN), date(-1), "x"), 400, "Pick today or a future date");
    }

    @Test
    @DisplayName("TC-CLS-005 · Re-open a date: students can book it again")
    void reopen() {
        OwnerLib ol = newApprovedLibrary("Closure Reopen " + RUN);
        long closureId = close(ol, date(7), "Holiday").id();
        expectStatus(delete("/api/owner/closures/" + closureId, ol.owner().token()), 200);
        book(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), date(7), "MORNING", null);
    }

    // ---------------------------------------------------------------- offers

    private Res coupon(OwnerLib ol, String code, int percent) {
        return post("/api/owner/offers", map("code", code, "title", "Exam season offer", "percent", percent, "maxDiscount", 100,
                "minAmount", 200, "validUntil", date(20), "active", true), ol.owner().token());
    }

    @Test
    @DisplayName("TC-OFR-001 · Create a coupon: students see it")
    void createCoupon() {
        OwnerLib ol = newApprovedLibrary("Offer " + RUN);
        Res r = coupon(ol, "EXAM20", 20);
        expectStatus(r, 200);
        assertTrue(get("/api/libraries/" + ol.libraryId() + "/offers", null).raw().contains("EXAM20"));
    }

    @Test
    @DisplayName("TC-OFR-002 · Coupon code must be 3-15 letters or digits")
    void codeFormat() {
        OwnerLib ol = newApprovedLibrary("Offer Code " + RUN);
        expectStatus(coupon(ol, "AB", 10), 400);
        expectStatus(coupon(ol, "EXAM-20!", 10), 400);
    }

    @Test
    @DisplayName("TC-OFR-003 · Duplicate code is refused")
    void duplicate() {
        OwnerLib ol = newApprovedLibrary("Offer Dup " + RUN);
        expectStatus(coupon(ol, "EXAM20", 20), 200);
        expectError(coupon(ol, "EXAM20", 10), 409, "You already have a coupon EXAM20");
    }

    @Test
    @DisplayName("TC-OFR-004 · Percent must be 1-90")
    void percentLimits() {
        OwnerLib ol = newApprovedLibrary("Offer Percent " + RUN);
        expectStatus(coupon(ol, "ZERO", 0), 400);
        expectStatus(coupon(ol, "NINETY1", 91), 400);
    }

    @Test
    @DisplayName("TC-OFR-005 / TC-OFR-006 / TC-OFR-007 · Edit, switch off and delete a coupon")
    void editOffDelete() {
        OwnerLib ol = newApprovedLibrary("Offer Edit " + RUN);
        long id = coupon(ol, "EDITME", 20).id();
        Res edited = put("/api/owner/offers/" + id, map("code", "EDITME", "title", "t", "percent", 25, "maxDiscount", 0,
                "minAmount", 0, "validUntil", "", "active", false), ol.owner().token());
        expectStatus(edited, 200);
        assertEquals(25, edited.body().path("percent").asInt());
        assertFalse(get("/api/libraries/" + ol.libraryId() + "/offers", null).raw().contains("EDITME"), "switched off = hidden");
        expectStatusIn(delete("/api/owner/offers/" + id, ol.owner().token()), 200, 204);
        assertEquals(0, get("/api/owner/offers", ol.owner().token()).body().size());
    }

    @Test
    @DisplayName("TC-OFR-008 · Editing another owner's coupon is refused")
    void editOthers() {
        OwnerLib a = newApprovedLibrary("Offer A " + RUN);
        OwnerLib b = newApprovedLibrary("Offer B " + RUN);
        long id = coupon(a, "MINE10", 10).id();
        Res r = put("/api/owner/offers/" + id, map("code", "MINE10", "title", "x", "percent", 90, "maxDiscount", 0,
                "minAmount", 0, "validUntil", "", "active", true), b.owner().token());
        expectError(r, 403, "Not your coupon");
    }

    @Test
    @DisplayName("TC-OFR-009 · Offers before adding a library")
    void offersNoLibrary() {
        Res r = post("/api/owner/offers", map("code", "EARLY10", "title", "x", "percent", 10, "maxDiscount", 0,
                "minAmount", 0, "validUntil", "", "active", true), newOwner().token());
        expectError(r, 400, "Add your library first");
    }
}
