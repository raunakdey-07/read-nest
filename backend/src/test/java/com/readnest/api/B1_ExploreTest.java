package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("B1 · Explore, library page & saved (EXP, LIB, SAV)")
class B1_ExploreTest extends ApiTestBase {

    private Res nearby(double radiusKm) {
        return get("/api/libraries/nearby?lat=" + BASE_LAT + "&lng=" + BASE_LNG + "&radiusKm=" + radiusKm, null);
    }

    private Res search(String q) {
        return get("/api/libraries/nearby?q=" + URLEncoder.encode(q, StandardCharsets.UTF_8), null);
    }

    private static boolean has(JsonNode list, String name) {
        for (JsonNode l : list) if (name.equals(l.path("name").asText())) return true;
        return false;
    }

    @Test
    @DisplayName("TC-EXP-001 · Libraries near a location are listed with distance, nearest first")
    void nearbyList() {
        Res r = nearby(10);
        expectStatus(r, 200);
        assertTrue(r.body().size() >= 3, "the three sample libraries");
        double last = -1;
        for (JsonNode l : r.body()) {
            assertEquals("APPROVED", l.path("status").asText());
            double d = l.path("distanceKm").asDouble();
            assertTrue(d >= last, "sorted by distance");
            last = d;
        }
    }

    @Test
    @DisplayName("TC-EXP-002 · Without a location (and no search) the API asks for one")
    void needsLocation() {
        expectError(get("/api/libraries/nearby", null), 400, "lat and lng are required");
    }

    @Test
    @DisplayName("TC-EXP-005 · Search by library name")
    void searchByName() {
        Res r = search("Reading Room");
        expectStatus(r, 200);
        assertTrue(has(r.body(), READING_ROOM), r.raw());
    }

    @Test
    @DisplayName("TC-EXP-006 · Search by city")
    void searchByCity() {
        Res r = search("Kolkata");
        expectStatus(r, 200);
        assertFalse(r.body().isEmpty());
    }

    @Test
    @DisplayName("TC-EXP-007 · Search with no results returns an empty list")
    void searchNothing() {
        Res r = search("zzzzqq");
        expectStatus(r, 200);
        assertEquals(0, r.body().size());
    }

    @Test
    @DisplayName("TC-EXP-008 · Search never shows pending libraries")
    void searchHidesPending() {
        String name = "Hidden Pending " + RUN;
        newPendingLibrary(name);
        Res r = search(name);
        expectStatus(r, 200);
        assertFalse(has(r.body(), name), "pending library must not appear");
    }

    @Test
    @DisplayName("TC-EXP-009 · Special characters in search cause no error (no SQL injection)")
    void searchInjection() {
        Res r = search("%_' OR '1'='1 ;--");
        expectStatus(r, 200);
        assertEquals(0, r.body().size(), "must not return every library");
    }

    @Test
    @DisplayName("TC-EXP-010 · A smaller radius never returns more libraries")
    void radius() {
        int small = nearby(0.5).body().size();
        int big = nearby(25).body().size();
        assertTrue(small <= big);
        for (JsonNode l : nearby(2).body()) assertTrue(l.path("distanceKm").asDouble() <= 2.01);
    }

    @Test
    @DisplayName("TC-LIB-001 · Library page data")
    void libraryDetail() {
        long id = sampleLibrary(READING_ROOM).path("id").asLong();
        Res r = get("/api/libraries/" + id, null);
        expectStatus(r, 200);
        assertEquals(READING_ROOM, r.body().path("name").asText());
        assertTrue(r.body().path("totalSeats").asInt() > 0);
        assertTrue(r.body().path("amenities").size() > 0);
        assertEquals(60, r.body().path("pricePerHour").asInt());
    }

    @Test
    @DisplayName("TC-LIB-004 · Live free seats by zone")
    void liveZones() {
        long id = sampleLibrary(READING_ROOM).path("id").asLong();
        Res r = get("/api/libraries/" + id + "/live?date=" + nextDate() + "&slot=EVENING", null);
        expectStatus(r, 200);
        assertTrue(r.body().size() >= 2, "several zones");
        for (JsonNode z : r.body()) assertTrue(z.path("free").asLong() <= z.path("total").asLong());
    }

    @Test
    @DisplayName("TC-LIB-005 · 7-day and 30-day prices use the plan discounts")
    void planPrices() {
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        long seat = freeSeat(lib, d, "MORNING", "STANDARD");
        Res one = post("/api/bookings/quote", bookingBody(lib, seat, d, "MORNING", null, 1, null), s.token());
        Res week = post("/api/bookings/quote", bookingBody(lib, seat, d, "MORNING", null, 7, null), s.token());
        expectStatus(one, 200);
        expectStatus(week, 200);
        assertEquals(7, week.body().path("days").asInt());
        assertTrue(week.body().path("total").asInt() <= 7 * one.body().path("total").asInt());
    }

    @Test
    @DisplayName("TC-LIB-006 · Only active, unexpired coupons are shown")
    void offersShown() {
        long id = sampleLibrary(READING_ROOM).path("id").asLong();
        Res r = get("/api/libraries/" + id + "/offers", null);
        expectStatus(r, 200);
        boolean found = false;
        for (JsonNode c : r.body()) {
            assertTrue(c.path("active").asBoolean());
            assertFalse(c.path("expired").asBoolean());
            if ("EXAM20".equals(c.path("code").asText())) found = true;
        }
        assertTrue(found, "EXAM20 is listed");
    }

    @Test
    @DisplayName("TC-LIB-008 · Closed dates are listed")
    void closuresShown() {
        OwnerLib ol = newApprovedLibrary("Closure View " + RUN);
        String d = date(5);
        expectStatus(post("/api/owner/libraries/" + ol.libraryId() + "/closures", map("date", d, "reason", "Diwali"), ol.owner().token()), 200);
        Res r = get("/api/libraries/" + ol.libraryId() + "/closures", null);
        expectStatus(r, 200);
        assertTrue(r.raw().contains(d) && r.raw().contains("Diwali"), r.raw());
    }

    @Test
    @DisplayName("TC-LIB-012 · Reviews list")
    void reviewsList() {
        long id = sampleLibrary(READING_ROOM).path("id").asLong();
        Res r = get("/api/libraries/" + id + "/reviews", null);
        expectStatus(r, 200);
        assertTrue(r.body().size() > 0, "sample reviews");
        JsonNode first = r.body().get(0);
        assertTrue(first.path("rating").asInt() >= 1 && first.path("rating").asInt() <= 5);
    }

    @Test
    @DisplayName("TC-LIB-013 · Pending library by direct link is not shown")
    void pendingByLink() {
        OwnerLib ol = newPendingLibrary("Pending Link " + RUN);
        expectError(get("/api/libraries/" + ol.libraryId(), null), 404, "Library not found");
    }

    @Test
    @DisplayName("TC-LIB-014 · Library id that does not exist")
    void unknownLibrary() {
        expectStatus(get("/api/libraries/999999", null), 404);
    }

    @Test
    @DisplayName("TC-SAV-001 / TC-SAV-002 · Save and unsave a library")
    void saveUnsave() {
        Account s = newStudent();
        long id = sampleLibrary(NIGHT_OWL).path("id").asLong();
        Res saved = post("/api/consumer/favourites/" + id, null, s.token());
        expectStatus(saved, 200);
        assertTrue(saved.raw().contains(String.valueOf(id)));
        assertEquals(1, get("/api/consumer/favourites", s.token()).body().size());
        Res removed = post("/api/consumer/favourites/" + id, null, s.token());
        expectStatus(removed, 200);
        assertEquals(0, get("/api/consumer/favourites", s.token()).body().size());
    }

    @Test
    @DisplayName("TC-SAV-003 · Saved list is kept on the server (new login sees it)")
    void savedAfterLogin() {
        Account s = newStudent();
        long id = sampleLibrary(SILENT_SHELF).path("id").asLong();
        expectStatus(post("/api/consumer/favourites/" + id, null, s.token()), 200);
        String newToken = login("CONSUMER", s.email(), s.password());
        Res ids = get("/api/consumer/favourites/ids", newToken);
        expectStatus(ids, 200);
        assertTrue(ids.raw().contains(String.valueOf(id)));
    }

    @Test
    @DisplayName("TC-SAV-004 · Empty saved list")
    void emptySaved() {
        Res r = get("/api/consumer/favourites", newStudent().token());
        expectStatus(r, 200);
        assertEquals(0, r.body().size());
    }

    @Test
    @DisplayName("TC-SAV-001 · Saving a library that does not exist is refused")
    void saveUnknown() {
        expectStatus(post("/api/consumer/favourites/999999", null, newStudent().token()), 404);
    }
}
