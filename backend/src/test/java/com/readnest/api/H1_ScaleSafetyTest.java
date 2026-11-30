package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Things that matter once many people use ReadNest at the same time, on several servers:
 * refresh tokens, "do it once" keys for money actions, encrypted PAN numbers, counters that can't lose updates,
 * health probes and request ids. Runs on SQLite here and on PostgreSQL in the cloud check.
 */
@DisplayName("H1 · Scale & safety: refresh tokens, idempotency, encryption, probes (TOK, IDM, SCL)")
class H1_ScaleSafetyTest extends ApiTestBase {

    @Autowired
    JdbcTemplate jdbc;

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    // ------------------------------------------------------------------ helpers

    /** The value of the rn_refresh cookie in a response, or null. */
    private static String refreshCookie(Res r) {
        for (String c : r.headers().allValues("set-cookie")) {
            if (c.startsWith("rn_refresh=")) return c.substring("rn_refresh=".length(), c.indexOf(';'));
        }
        return null;
    }

    private static String setCookieHeader(Res r) {
        return r.headers().allValues("set-cookie").stream().filter(c -> c.startsWith("rn_refresh=")).findFirst().orElse("");
    }

    private Res loginRes(Account a) {
        return call("POST", "/api/auth/login", map("role", a.role(), "email", a.email(), "password", a.password()), null,
                Map.of("X-Forwarded-For", newIp()));
    }

    private Res refresh(String cookie) {
        return call("POST", "/api/auth/refresh", null, null, cookie == null ? Map.of() : Map.of("Cookie", "rn_refresh=" + cookie));
    }

    private Res withKey(String path, Object body, String token, String key) {
        return call("POST", path, body, token, Map.of("Idempotency-Key", key));
    }

    private static String key() {
        return "test-" + UUID.randomUUID();
    }

    // ------------------------------------------------------------------ refresh tokens (TOK)

    @Test
    @DisplayName("TC-TOK-001 · Logging in also sets a 'stay logged in' cookie that page scripts cannot read")
    void loginSetsCookie() {
        Res r = loginRes(newStudent());
        expectStatus(r, 200);
        String header = setCookieHeader(r);
        assertNotNull(refreshCookie(r), "rn_refresh cookie set");
        assertTrue(header.contains("HttpOnly"), header);
        assertTrue(header.contains("SameSite=Strict"), header);
        assertTrue(header.contains("Path=/api/auth"), header);
        assertTrue(header.contains("Max-Age=2592000"), "30 days: " + header);
    }

    @Test
    @DisplayName("TC-TOK-002 · Refresh gives a new working login token and replaces the cookie")
    void refreshWorks() {
        Account s = newStudent();
        String cookie = refreshCookie(loginRes(s));
        Res r = refresh(cookie);
        expectStatus(r, 200);
        String token = r.body().path("token").asText();
        assertFalse(token.isBlank());
        expectStatus(get("/api/me", token), 200);
        assertEquals(s.email(), r.body().path("user").path("email").asText());
        String next = refreshCookie(r);
        assertNotNull(next);
        assertNotEquals(cookie, next, "the cookie is rotated");
        expectStatus(refresh(next), 200);
    }

    @Test
    @DisplayName("TC-TOK-003 · Refresh without the cookie is refused")
    void refreshNeedsCookie() {
        expectStatus(refresh(null), 401);
        expectStatus(refresh("not-a-real-token"), 401);
    }

    @Test
    @DisplayName("TC-TOK-004 · An old refresh token used again later cancels that login (stolen-token protection)")
    void reuseRevokesFamily() {
        String first = refreshCookie(loginRes(newStudent()));
        String second = refreshCookie(refresh(first));
        // pretend the first token was used a minute ago (outside the 10-second grace for two open tabs)
        jdbc.update("update refresh_tokens set revoked_at = ? where revoked_at is not null", System.currentTimeMillis() - 60_000);
        expectStatus(refresh(first), 401);
        expectStatus(refresh(second), 401);   // the whole login (family) is cancelled
    }

    @Test
    @DisplayName("TC-TOK-005 · Two tabs refreshing at the same moment: the loser is refused but nobody is logged out")
    void twoTabsGrace() {
        String first = refreshCookie(loginRes(newStudent()));
        String second = refreshCookie(refresh(first));
        expectStatus(refresh(first), 401);    // the other tab, a moment later
        expectStatus(refresh(second), 200);   // the login still works
    }

    @Test
    @DisplayName("TC-TOK-006 · Log out ends the login: the cookie stops working and is removed")
    void logoutRevokes() {
        String cookie = refreshCookie(loginRes(newStudent()));
        Res out = call("POST", "/api/auth/logout", null, null, Map.of("Cookie", "rn_refresh=" + cookie));
        expectStatus(out, 200);
        assertTrue(setCookieHeader(out).contains("Max-Age=0"), "cookie removed: " + setCookieHeader(out));
        expectStatus(refresh(cookie), 401);
    }

    @Test
    @DisplayName("TC-TOK-007 · A blocked account cannot refresh")
    void blockedCannotRefresh() {
        Account s = newStudent();
        String cookie = refreshCookie(loginRes(s));
        expectStatus(patch("/api/admin/users/CONSUMER/" + s.id() + "/active", map("active", false), adminToken()), 200);
        expectStatusIn(refresh(cookie), 401, 403);
        patch("/api/admin/users/CONSUMER/" + s.id() + "/active", map("active", true), adminToken());
    }

    @Test
    @DisplayName("TC-TOK-008 · Only a hash of the refresh token is stored")
    void onlyHashStored() {
        String cookie = refreshCookie(loginRes(newOwner()));
        assertEquals(0, count("select count(*) from refresh_tokens where token_hash = ?", cookie));
        assertEquals(1, count("select count(*) from refresh_tokens where length(token_hash) = 64 and token_hash = ?",
                com.readnest.idempotency.IdempotencyService.sha256(cookie)));
    }

    // ------------------------------------------------------------------ idempotency keys (IDM)

    @Test
    @DisplayName("TC-IDM-001 · Same wallet top-up sent twice with one key: money added once, same answer back")
    void topUpOnce() {
        Account s = newStudent();
        String k = key();
        Res a = withKey("/api/consumer/wallet/topup", map("amount", 500), s.token(), k);
        Res b = withKey("/api/consumer/wallet/topup", map("amount", 500), s.token(), k);
        expectStatus(a, 200);
        expectStatus(b, 200);
        assertEquals("true", b.headers().firstValue("Idempotent-Replayed").orElse(""));
        assertEquals(a.body().path("balance").asInt(), b.body().path("balance").asInt());
        assertEquals(500, walletBalance(s));
    }

    @Test
    @DisplayName("TC-IDM-002 · Same booking sent twice with one key: one booking, same booking code")
    void bookingOnce() {
        Account s = newStudent();
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        Map<String, Object> body = bookingBody(lib, freeSeat(lib, d, "MORNING", "STANDARD"), d, "MORNING", null, 1, null);
        String k = key();
        Res a = withKey("/api/bookings", body, s.token(), k);
        Res b = withKey("/api/bookings", body, s.token(), k);
        expectStatus(a, 200);
        expectStatus(b, 200);
        assertEquals(a.body().path("code").asText(), b.body().path("code").asText());
        assertEquals(1, get("/api/bookings/mine", s.token()).body().size());
    }

    @Test
    @DisplayName("TC-IDM-003 · Same key with a different request is refused (422)")
    void differentBody() {
        Account s = newStudent();
        String k = key();
        expectStatus(withKey("/api/consumer/wallet/topup", map("amount", 100), s.token(), k), 200);
        expectError(withKey("/api/consumer/wallet/topup", map("amount", 200), s.token(), k), 422, "different request");
        assertEquals(100, walletBalance(s));
    }

    @Test
    @DisplayName("TC-IDM-004 · Without a key nothing changes: two top-ups add twice")
    void noKey() {
        Account s = newStudent();
        topUp(s, 100);
        topUp(s, 100);
        assertEquals(200, walletBalance(s));
    }

    @Test
    @DisplayName("TC-IDM-005 · Keys belong to one user: another student can use the same key")
    void perUser() {
        String k = key();
        Account a = newStudent(), b = newStudent();
        expectStatus(withKey("/api/consumer/wallet/topup", map("amount", 50), a.token(), k), 200);
        expectStatus(withKey("/api/consumer/wallet/topup", map("amount", 70), b.token(), k), 200);
        assertEquals(50, walletBalance(a));
        assertEquals(70, walletBalance(b));
    }

    @Test
    @DisplayName("TC-IDM-006 · A badly formed key is refused (400)")
    void badKey() {
        expectError(withKey("/api/consumer/wallet/topup", map("amount", 50), newStudent().token(), "a b"), 400, "Idempotency-Key");
    }

    @Test
    @DisplayName("TC-IDM-007 · A refused request is remembered too (same error again, no second try)")
    void errorsReplayed() {
        Account s = newStudent();
        String k = key();
        Res a = withKey("/api/consumer/wallet/topup", map("amount", 5), s.token(), k);   // below Rs 10
        Res b = withKey("/api/consumer/wallet/topup", map("amount", 5), s.token(), k);
        expectStatus(a, 400);
        expectStatus(b, 400);
        assertEquals(a.msg(), b.msg());
        assertEquals("true", b.headers().firstValue("Idempotent-Replayed").orElse(""));
    }

    @Test
    @DisplayName("TC-IDM-008 · Ten taps at once with one key: exactly one top-up")
    void parallelSameKey() throws Exception {
        Account s = newStudent();
        String k = key();
        List<Res> all = parallel(10, i -> withKey("/api/consumer/wallet/topup", map("amount", 300), s.token(), k));
        assertTrue(all.stream().allMatch(r -> r.status() == 200 || r.status() == 409),
                "200 or 'still processing', got " + all.stream().map(r -> r.status() + " " + r.msg()).toList());
        assertEquals(300, walletBalance(s));
    }

    // ------------------------------------------------------------------ data safety with many servers (SCL)

    @Test
    @DisplayName("TC-SCL-001 · PAN numbers are stored encrypted, but owner and admin still see them")
    void panEncrypted() {
        Account owner = newOwner();
        expectStatus(submitKyc(owner), 200);
        String raw = jdbc.queryForObject("select pan_number from owner_kyc where owner_id = ?", String.class, Long.valueOf(owner.id()));
        assertNotNull(raw);
        assertTrue(raw.startsWith("enc:v1:"), "stored encrypted: " + raw);
        assertFalse(raw.contains("ABCDE"), "no plain PAN in the database");
        Res mine = get("/api/owner/kyc", owner.token());
        expectStatus(mine, 200);
        assertTrue(mine.body().path("panNumber").asText().matches("[A-Z]{5}[0-9]{4}[A-Z]"), mine.raw());
        Res admin = get("/api/admin/kyc/" + owner.id(), adminToken());
        expectStatus(admin, 200);
        assertEquals(mine.body().path("panNumber").asText(), admin.body().path("panNumber").asText());
    }

    @Test
    @DisplayName("TC-SCL-002 · Coupon use count is exact when many students book at the same moment")
    void couponCountExact() throws Exception {
        OwnerLib ol = newApprovedLibrary("Coupon Rush " + RUN);
        expectStatus(post("/api/owner/offers", map("code", "RUSH5", "title", "Rush", "percent", 5, "maxDiscount", 0,
                "minAmount", 0, "validUntil", "", "active", true), ol.owner().token()), 200);
        List<Long> seats = ownerSeatIds(ol);
        String d = nextDate();
        List<Account> students = new ArrayList<>();
        for (int i = 0; i < 6; i++) students.add(newStudent());
        List<Res> all = parallel(6, i -> post("/api/bookings",
                bookingBody(ol.libraryId(), seats.get(i), d, "AFTERNOON", null, 1, "RUSH5"), students.get(i).token()));
        long ok = all.stream().filter(r -> r.status() == 200).count();
        assertEquals(6, ok, all.stream().map(Res::raw).toList().toString());
        assertEquals(6, count("select used_count from coupons where library_id = ? and code = 'RUSH5'", ol.libraryId()));
    }

    @Test
    @DisplayName("TC-SCL-003 · Wallet limit holds when top-ups arrive at the same moment")
    void walletLimitParallel() throws Exception {
        Account s = newStudent();
        List<Res> all = parallel(6, i -> post("/api/consumer/wallet/topup", map("amount", 10_000), s.token()));
        long ok = all.stream().filter(r -> r.status() == 200).count();
        assertEquals(5, ok, "only 5 x Rs 10,000 fit under the Rs 50,000 limit");
        assertEquals(50_000, walletBalance(s));
    }

    @Test
    @DisplayName("TC-SCL-004 · Health probes for the cloud platform answer")
    void probes() {
        Res live = get("/actuator/health/liveness", null);
        Res ready = get("/actuator/health/readiness", null);
        expectStatus(live, 200);
        expectStatus(ready, 200);
        assertEquals("UP", live.body().path("status").asText());
        assertEquals("UP", ready.body().path("status").asText());
        assertTrue(ready.body().path("components").isMissingNode(), "no internal details shown");
    }

    @Test
    @DisplayName("TC-SCL-005 · Every answer carries a request id (sent back when the load balancer gives one)")
    void requestIds() {
        Res a = get("/api/health", null);
        assertTrue(a.headers().firstValue("X-Request-Id").orElse("").length() >= 8);
        Res b = call("GET", "/api/health", null, null, Map.of("X-Request-Id", "lb-req-12345678"));
        assertEquals("lb-req-12345678", b.headers().firstValue("X-Request-Id").orElse(""));
        Res c = call("GET", "/api/health", null, null, Map.of("X-Request-Id", "bad id with spaces"));
        assertNotEquals("bad id with spaces", c.headers().firstValue("X-Request-Id").orElse(""));
    }

    @Test
    @DisplayName("TC-SCL-006 · Health check names the SQL database in use")
    void healthNamesDatabase() {
        JsonNode h = get("/api/health", null).body();
        assertTrue(h.path("sql").asText().startsWith("UP"));
        assertTrue(h.path(POSTGRES ? "postgresql" : "sqlite").asText().startsWith("UP"));
    }

    // ------------------------------------------------------------------ util

    private interface Call {
        Res run(int i) throws Exception;
    }

    private static List<Res> parallel(int n, Call call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            List<Callable<Res>> jobs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int k = i;
                jobs.add(() -> call.run(k));
            }
            List<Res> out = new ArrayList<>();
            for (Future<Res> f : pool.invokeAll(jobs)) out.add(f.get());
            return out;
        } finally {
            pool.shutdownNow();
        }
    }
}
