package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("E1 · Security, database, two-users-at-once & health (SEC, DB, CON, DEP)")
class E1_SecurityDataTest extends ApiTestBase {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MongoTemplate mongo;

    /** Runs a SELECT COUNT(*) on the test SQLite database. */
    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    // ---------------------------------------------------------------- security

    @Test
    @DisplayName("TC-SEC-001 · Private API without a token is refused")
    void noToken() {
        expectStatusIn(get("/api/bookings/mine", null), 401, 403);
        expectStatusIn(get("/api/owner/libraries", null), 401, 403);
        expectStatusIn(get("/api/admin/users", null), 401, 403);
    }

    @Test
    @DisplayName("TC-SEC-002 · Tampered token is refused")
    void tamperedToken() {
        String t = newStudent().token();
        char last = t.charAt(t.length() - 2);
        String bad = t.substring(0, t.length() - 2) + (last == 'A' ? 'B' : 'A') + t.charAt(t.length() - 1);
        expectStatusIn(get("/api/me", bad), 401, 403);
    }

    @Test
    @DisplayName("TC-SEC-003 / TC-SEC-004 / TC-SEC-005 · Each role can only use its own APIs")
    void roles() {
        String student = newStudent().token(), owner = newOwner().token();
        expectStatus(get("/api/owner/libraries", student), 403);
        expectStatus(post("/api/admin/libraries/1/approve", null, owner), 403);
        expectStatus(post("/api/payments/wallet", map("amount", 100), owner), 403);
        expectStatus(get("/api/consumer/wallet", owner), 403);
    }

    @Test
    @DisplayName("TC-SEC-006 · Webhook is reachable without a token but checks the signature")
    void webhookPublic() {
        expectError(post("/api/payments/webhook", "{}", null), 403, "Bad webhook signature");
    }

    @Test
    @DisplayName("TC-SEC-008 · Script in a library name is stored as text, served as JSON")
    void xss() {
        String evil = "<img src=x onerror=alert(1)>";
        OwnerLib ol = newPendingLibrary(evil);
        Res r = get("/api/owner/libraries/" + ol.libraryId(), ol.owner().token());
        expectStatus(r, 200);
        assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertEquals(evil, r.body().path("name").asText());
    }

    @Test
    @DisplayName("TC-SEC-009 · SQL injection in login and coupon has no effect")
    void sqlInjection() {
        expectStatusIn(post("/api/auth/login", map("role", "ADMIN", "email", "' OR '1'='1", "password", "' OR '1'='1"), null), 400, 401);
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        Res q = post("/api/bookings/quote", bookingBody(lib, freeSeat(lib, d, "MORNING", null), d, "MORNING", null, 1, "' OR '1'='1"), s.token());
        expectStatus(q, 200);
        assertEquals(0, q.body().path("couponDiscount").asInt());
    }

    @Test
    @DisplayName("TC-SEC-010 · NoSQL injection in login is refused")
    void noSqlInjection() {
        Res r = post("/api/auth/login", "{\"role\":\"CONSUMER\",\"email\":{\"$ne\":null},\"password\":{\"$ne\":null}}", null);
        expectStatus(r, 400);
        assertFalse(r.raw().contains("token"));
    }

    @Test
    @DisplayName("TC-SEC-011 · CORS allows only the app's own address")
    void cors() {
        HttpRequest good = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/health"))
                .header("Origin", "http://localhost:5173").GET().build();
        HttpRequest evil = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/health"))
                .header("Origin", "http://evil.example.com").GET().build();
        assertEquals("http://localhost:5173", send(good).headers().firstValue("Access-Control-Allow-Origin").orElse(""));
        assertTrue(send(evil).headers().firstValue("Access-Control-Allow-Origin").isEmpty(), "no CORS header for other sites");
    }

    @Test
    @DisplayName("TC-SEC-012 · Security headers are sent")
    void headers() {
        Res r = get("/api/health", null);
        assertEquals("nosniff", r.headers().firstValue("X-Content-Type-Options").orElse(""));
        assertEquals("DENY", r.headers().firstValue("X-Frame-Options").orElse(""));
        assertFalse(r.headers().firstValue("Referrer-Policy").orElse("").isEmpty());
    }

    @Test
    @DisplayName("TC-SEC-016 · Too many code requests from one address are refused")
    void otpRateLimit() {
        String ip = newIp();
        for (int i = 0; i < 20; i++) {
            expectStatus(postFrom(ip, "/api/auth/otp/request", map("role", "CONSUMER", "email", uniqueEmail("flood"))), 200);
        }
        expectError(postFrom(ip, "/api/auth/otp/request", map("role", "CONSUMER", "email", uniqueEmail("flood"))), 400, "Too many requests");
    }

    @Test
    @DisplayName("TC-SEC-017 · Passwords are never returned")
    void noPasswords() {
        Account s = newStudent();
        String all = get("/api/me", s.token()).raw() + get("/api/admin/users", adminToken()).raw();
        assertFalse(all.toLowerCase().contains("password"), "no password fields in responses");
    }

    @Test
    @DisplayName("TC-SEC-007 · Changing ids in the URL never shows other people's data")
    void idor() {
        Account a = newStudent(), b = newStudent();
        JsonNode booking = bookAnywhere(a, null);
        long id = booking.path("id").asLong();
        expectStatus(post("/api/bookings/" + id + "/cancel", null, b.token()), 404);
        expectStatus(post("/api/bookings/" + id + "/self-check-in", map("lat", 1.0, "lng", 1.0, "code", "AAAAAA"), b.token()), 404);
        expectStatus(post("/api/bookings/" + id + "/review", map("rating", 1, "text", "x"), b.token()), 404);
        OwnerLib x = newPendingLibrary("IDOR A " + RUN), y = newPendingLibrary("IDOR B " + RUN);
        expectStatusIn(get("/api/owner/libraries/" + x.libraryId(), y.owner().token()), 403, 404);
        expectStatusIn(get("/api/owner/libraries/" + x.libraryId() + "/seats", y.owner().token()), 403, 404);
    }

    // ---------------------------------------------------------------- database

    @Test
    @DisplayName("TC-DB-001 · Students are stored in MongoDB (not SQLite)")
    void studentsInMongo() {
        Account s = newStudent();
        assertTrue(mongo.exists(Query.query(Criteria.where("email").is(s.email())), "consumers"), "student document in MongoDB");
        int inSqlite = count("select count(*) from staff_users where email = ?", s.email());
        assertEquals(0, inSqlite);
    }

    @Test
    @DisplayName("TC-DB-002 · Owners, libraries and bookings are stored in SQLite")
    void staffInSqlite() {
        OwnerLib ol = newApprovedLibrary("SQLite Check " + RUN);
        JsonNode b = book(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", null);
        assertEquals(1, count("select count(*) from staff_users where email = ?", ol.owner().email()));
        assertEquals(1, count("select count(*) from libraries where id = ?", ol.libraryId()));
        assertEquals(1, count("select count(*) from bookings where id = ?", b.path("id").asLong()));
    }

    @Test
    @DisplayName("TC-DB-003 · The database itself refuses two holds on one seat/date/part")
    void uniqueHold() {
        JsonNode b = bookAnywhere(newStudent(), null);
        Map<String, Object> hold = jdbc.queryForMap("select seat_id, date, part from seat_holds where booking_id = ? limit 1", b.path("id").asLong());
        boolean refused = false;
        try {
            jdbc.update("insert into seat_holds (seat_id, date, part, booking_id) values (?, ?, ?, ?)",
                    hold.get("seat_id"), hold.get("date"), hold.get("part"), 999999L);
        } catch (Exception e) {
            refused = true;
        }
        assertTrue(refused, "UNIQUE(seat_id, date, part) must stop a second hold");
    }

    @Test
    @DisplayName("TC-DB-004 · Cancelling releases the seat holds")
    void holdsReleased() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        long id = b.path("id").asLong();
        assertTrue(count("select count(*) from seat_holds where booking_id = ?", id) > 0);
        expectStatus(post("/api/bookings/" + id + "/cancel", null, s.token()), 200);
        assertEquals(0, count("select count(*) from seat_holds where booking_id = ?", id));
    }

    @Test
    @DisplayName("TC-DB-005 · A 7-day pass holds 7 days; a full-day pass holds 3 parts a day")
    void holdCounts() {
        Account s = newStudent();
        long lib = sampleLibrary(READING_ROOM).path("id").asLong();
        String d = date(14);
        Res week = post("/api/bookings", bookingBody(lib, freeSeat(lib, d, "MORNING", "STANDARD", 7), d, "MORNING", null, 7, null), s.token());
        expectStatus(week, 200);
        assertEquals(7, count("select count(*) from seat_holds where booking_id = ?", week.id()));
        Res full = post("/api/bookings", bookingBody(lib, freeSeat(lib, d, "FULL_DAY", "STANDARD", 7), d, "FULL_DAY", null, 7, null), s.token());
        expectStatus(full, 200);
        assertEquals(21, count("select count(*) from seat_holds where booking_id = ?", full.id()));
    }

    // ---------------------------------------------------------------- two users at once

    private List<Res> race(int n, Callable<Res> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Res>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return call.call();
            }));
        }
        start.countDown();
        List<Res> out = new ArrayList<>();
        for (Future<Res> f : futures) out.add(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();
        return out;
    }

    @Test
    @DisplayName("TC-CON-001 / TC-CON-002 · 20 students try the same seat at once: exactly one wins")
    void sameSeatRace() throws Exception {
        long lib = sampleLibrary(NIGHT_OWL).path("id").asLong();
        String d = nextDate();
        long seat = freeSeat(lib, d, "EVENING", "STANDARD");
        List<Account> students = new ArrayList<>();
        for (int i = 0; i < 20; i++) students.add(newStudent());
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
        List<Res> results = race(20, () -> tryBook(students.get(next.getAndIncrement()), lib, seat, d, "EVENING", null));
        long ok = results.stream().filter(r -> r.status() == 200).count();
        long conflict = results.stream().filter(r -> r.status() == 409).count();
        assertEquals(1, ok, "exactly one booking succeeds");
        assertEquals(19, conflict, "all others get 409");
        assertEquals(1, count("select count(*) from bookings where seat_id = ? and date = ? and status <> 'CANCELLED'", seat, d));
    }

    @Test
    @DisplayName("TC-CON-003 · Wallet double spend: two bookings at once with money for one")
    void walletRace() throws Exception {
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d1 = nextDate(), d2 = nextDate();
        long seat1 = freeSeat(lib, d1, "MORNING", "STANDARD"), seat2 = freeSeat(lib, d2, "MORNING", "STANDARD");
        int price = post("/api/bookings/quote", bookingBody(lib, seat1, d1, "MORNING", null, 1, null), s.token()).body().path("total").asInt();
        topUp(s, Math.max(10, price + price / 2));   // enough for one, not two
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
        List<Res> results = race(2, () -> next.getAndIncrement() == 0
                ? tryBook(s, lib, seat1, d1, "MORNING", "WALLET")
                : tryBook(s, lib, seat2, d2, "MORNING", "WALLET"));
        assertEquals(1, results.stream().filter(r -> r.status() == 200).count());
        assertTrue(walletBalance(s) >= 0, "balance never negative");
    }

    // ---------------------------------------------------------------- health

    @Test
    @DisplayName("TC-DEP-001 · Health check shows both databases UP")
    void health() {
        Res r = get("/api/health", null);
        expectStatus(r, 200);
        assertEquals("UP", r.body().path("status").asText());
        assertTrue(r.body().path("sql").asText().startsWith("UP"));
        assertTrue(r.body().path(POSTGRES ? "postgresql" : "sqlite").asText().startsWith("UP"));
        assertTrue(r.body().path("mongodb").asText().contains(MONGO_DB), "tests use the throwaway test database");
    }
}
