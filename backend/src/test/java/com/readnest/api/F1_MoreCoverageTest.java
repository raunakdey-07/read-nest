package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.readnest.booking.Booking;
import com.readnest.booking.BookingRepository;
import com.readnest.booking.BookingStatus;
import com.readnest.config.SchemaUpgrades;
import com.readnest.payment.PaymentService;
import com.readnest.review.Review;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("F1 · More coverage: sessions, pricing, risk rules, jobs, database, load (LOG, PRC, CLS, RSK, JOB, DB, CON, PRF, NOT...)")
class F1_MoreCoverageTest extends ApiTestBase {

    @Autowired JdbcTemplate jdbc;
    @Autowired MongoTemplate mongo;
    @Autowired BookingRepository bookingRepo;
    @Autowired PaymentService payments;
    @Autowired SchemaUpgrades upgrades;

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    private static String nextDayOfWeek(DayOfWeek dow) {
        LocalDate d = LocalDate.now().plusDays(2);
        while (d.getDayOfWeek() != dow) d = d.plusDays(1);
        return d.toString();
    }

    private Res quote(Account s, long lib, long seat, String date, String slot, int days) {
        Res r = post("/api/bookings/quote", bookingBody(lib, seat, date, slot, null, days, null), s.token());
        expectStatus(r, 200);
        return r;
    }

    private JsonNode alertFor(String text) {
        for (JsonNode a : get("/api/admin/alerts", adminToken()).body()) {
            if (a.path("title").asText().contains(text)) return a;
        }
        return null;
    }

    private List<Res> race(int n, Callable<Res> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Res>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) futures.add(pool.submit(() -> { start.await(); return call.call(); }));
        start.countDown();
        List<Res> out = new ArrayList<>();
        for (Future<Res> f : futures) out.add(f.get(120, TimeUnit.SECONDS));
        pool.shutdown();
        return out;
    }

    // ---------------------------------------------------------------- sessions

    @Test
    @DisplayName("TC-LOG-015 / TC-LOG-016 · The same login token keeps working on later requests (session survives reload / restart of the browser)")
    void tokenReused() {
        Account s = newStudent();
        for (int i = 0; i < 3; i++) expectStatus(get("/api/me", s.token()), 200);
        expectStatus(get("/api/bookings/mine", s.token()), 200);
    }

    @Test
    @DisplayName("TC-OTP-015 · Login codes have a TTL index, so MongoDB deletes them after expiry")
    void otpTtlIndex() {
        boolean ttl = false;
        for (Document ix : mongo.getCollection("otp_codes").listIndexes()) {
            if (ix.containsKey("expireAfterSeconds")) ttl = true;
        }
        assertTrue(ttl, "otp_codes needs an index with expireAfterSeconds");
    }

    // ---------------------------------------------------------------- pricing

    @Test
    @DisplayName("TC-PRC-002 · 7-day and 30-day passes get the owner's discounts (10% and 20%)")
    void planDiscounts() {
        OwnerLib ol = newApprovedLibrary("Plan Discounts " + RUN);   // Rs 40/h, week 10%, month 20%, no weekend extra
        Account s = newStudent();
        long seat = ownerSeatIds(ol).get(0);
        String d = date(2);
        assertEquals(240, quote(s, ol.libraryId(), seat, d, "MORNING", 1).body().path("total").asInt());
        assertEquals(1512, quote(s, ol.libraryId(), seat, d, "MORNING", 7).body().path("total").asInt());    // 7 x 240 - 10%
        assertEquals(5760, quote(s, ol.libraryId(), seat, d, "MORNING", 30).body().path("total").asInt());   // 30 x 240 - 20%
    }

    @Test
    @DisplayName("TC-PRC-003 · Peak pricing applies only to the peak slot")
    void peakPricing() {
        OwnerLib ol = newApprovedLibrary("Peak Price " + RUN);
        Map<String, Object> body = libraryBody("Peak Price " + RUN);
        body.put("peakSlot", "AFTERNOON");
        body.put("peakPercent", 25);
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 200);
        Account s = newStudent();
        long seat = ownerSeatIds(ol).get(0);
        String d = nextDayOfWeek(DayOfWeek.WEDNESDAY);
        assertEquals(250, quote(s, ol.libraryId(), seat, d, "AFTERNOON", 1).body().path("total").asInt());   // 40 x 5 x 1.25
        assertEquals(200, quote(s, ol.libraryId(), seat, d, "EVENING", 1).body().path("total").asInt());
    }

    @Test
    @DisplayName("TC-PRC-004 · Weekend pricing applies on Saturday and Sunday only")
    void weekendPricing() {
        OwnerLib ol = newApprovedLibrary("Weekend Price " + RUN);
        Map<String, Object> body = libraryBody("Weekend Price " + RUN);
        body.put("weekendPercent", 15);
        expectStatus(put("/api/owner/libraries/" + ol.libraryId(), body, ol.owner().token()), 200);
        Account s = newStudent();
        long seat = ownerSeatIds(ol).get(0);
        assertEquals(276, quote(s, ol.libraryId(), seat, nextDayOfWeek(DayOfWeek.SUNDAY), "MORNING", 1).body().path("total").asInt());
        assertEquals(240, quote(s, ol.libraryId(), seat, nextDayOfWeek(DayOfWeek.FRIDAY), "MORNING", 1).body().path("total").asInt());
    }

    // ---------------------------------------------------------------- owner

    @Test
    @DisplayName("TC-CLS-006 · Closing a date that already has bookings is allowed; existing bookings stay")
    void closureWithBookings() {
        OwnerLib ol = newApprovedLibrary("Closure Booked " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(8), "MORNING", null);
        expectStatus(post("/api/owner/libraries/" + ol.libraryId() + "/closures", map("date", date(8), "reason", "Repairs"), ol.owner().token()), 200);
        assertEquals("CONFIRMED", get("/api/bookings/mine", s.token()).body().get(0).path("status").asText());
        expectStatus(tryBook(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(1), date(8), "EVENING", null), 400);
        assertTrue(b.path("id").asLong() > 0);
    }

    @Test
    @DisplayName("TC-APR-003 · Admin verifies owner documents; the owner is told")
    void verifyKyc() {
        OwnerLib ol = newPendingLibrary("Verify Docs " + RUN);
        Res v = post("/api/admin/kyc/" + ol.owner().id() + "/verify", null, adminToken());
        expectStatus(v, 200);
        assertEquals("VERIFIED", v.body().path("status").asText());
        assertEquals("VERIFIED", get("/api/owner/kyc", ol.owner().token()).body().path("status").asText());
        assertTrue(get("/api/notifications", ol.owner().token()).raw().contains("Identity verified"));
    }

    @Test
    @DisplayName("TC-NOT-004 · Each event sends the right notification to the right person")
    void notificationsPerEvent() {
        OwnerLib ol = newPendingLibrary("Notify All " + RUN);
        expectStatus(post("/api/admin/kyc/" + ol.owner().id() + "/verify", null, adminToken()), 200);
        expectStatus(post("/api/owner/libraries/" + ol.libraryId() + "/seats/generate",
                map("rowStart", "A", "rows", 1, "cols", 4, "type", "STANDARD", "priceMultiplier", 1.0, "zone", "Hall"), ol.owner().token()), 200);
        expectStatus(post("/api/admin/libraries/" + ol.libraryId() + "/approve", null, adminToken()), 200);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), nextDate(), "MORNING", "PAY_AT_LIBRARY");
        expectStatus(post("/api/owner/bookings/" + b.path("code").asText() + "/mark-paid", null, ol.owner().token()), 200);
        JsonNode b2 = book(s, ol.libraryId(), ownerSeatIds(ol).get(1), nextDate(), "EVENING", null);
        expectStatus(post("/api/bookings/" + b2.path("id").asLong() + "/cancel", null, s.token()), 200);

        String owner = get("/api/notifications", ol.owner().token()).raw();
        String student = get("/api/notifications", s.token()).raw();
        assertTrue(owner.contains("Identity verified"), "owner: KYC verified");
        assertTrue(owner.contains("Your library is live"), "owner: library approved");
        assertTrue(owner.contains("New booking"), "owner: new booking");
        assertTrue(owner.contains("Booking cancelled"), "owner: booking cancelled");
        assertTrue(student.contains("Booking confirmed"), "student: booking confirmed");
        assertTrue(student.contains("Payment received"), "student: payment received");
        assertTrue(!student.contains("Your library is live"), "student never gets owner notifications");
    }

    @Test
    @DisplayName("TC-ORV-003 · Empty reply to a review is refused")
    void emptyReply() {
        String slot = slotNow();
        OwnerLib ol = newApprovedLibrary("Empty Reply " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), slot, null);
        expectStatus(post("/api/owner/bookings/" + b.path("code").asText() + "/check-in", null, ol.owner().token()), 200);
        expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/review", map("rating", 4, "text", "Good"), s.token()), 200);
        String id = get("/api/owner/reviews", ol.owner().token()).body().get(0).path("id").asText();
        expectStatus(post("/api/owner/reviews/" + id + "/reply", map("text", ""), ol.owner().token()), 400);
    }

    // ---------------------------------------------------------------- risk alerts

    @Test
    @DisplayName("TC-RSK-002 · Two past bookings never checked in raise a no-show alert")
    void noShows() {
        String name = "NoShow " + RUN.substring(0, 5);
        Account s = register("CONSUMER", name);
        for (int i = 0; i < 2; i++) {
            JsonNode b = bookAnywhere(s, null);
            jdbc.update("update bookings set date = ?, end_date = ? where id = ?", date(-3 - i), date(-3 - i), b.path("id").asLong());
        }
        JsonNode a = alertFor(name);
        assertTrue(a != null && a.path("title").asText().contains("didn't show up"), "alert: " + a);
    }

    @Test
    @DisplayName("TC-RSK-004 · Three completed visits never marked paid raise a HIGH alert for the library")
    void unpaidCompleted() {
        OwnerLib ol = newApprovedLibrary("Unpaid Lib " + RUN.substring(0, 5));
        for (int i = 0; i < 3; i++) {
            JsonNode b = book(newStudent(), ol.libraryId(), ownerSeatIds(ol).get(i), nextDate(), "MORNING", "PAY_AT_LIBRARY");
            jdbc.update("update bookings set status = 'COMPLETED', paid = ? where id = ?", false, b.path("id").asLong());
        }
        JsonNode a = alertFor("Unpaid Lib " + RUN.substring(0, 5));
        assertTrue(a != null && a.path("title").asText().contains("never marked paid"), "alert: " + a);
        assertEquals("HIGH", a.path("severity").asText());
    }

    @Test
    @DisplayName("TC-RSK-005 · A library with 40%+ cancellations (5+ bookings) raises an alert")
    void highCancelRate() {
        OwnerLib ol = newApprovedLibrary("Cancel Lib " + RUN.substring(0, 5));
        List<Long> seatIds = ownerSeatIds(ol);
        for (int i = 0; i < 5; i++) {
            Account s = newStudent();
            JsonNode b = book(s, ol.libraryId(), seatIds.get(i), nextDate(), "MORNING", null);
            if (i < 2) expectStatus(post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token()), 200);
        }
        JsonNode a = alertFor("Cancel Lib " + RUN.substring(0, 5));
        assertTrue(a != null, "alert raised");
        assertEquals("MEDIUM", a.path("severity").asText());
    }

    @Test
    @DisplayName("TC-RSK-006 · A library rated 2.5 or lower (3+ reviews) raises an alert")
    void lowRating() {
        OwnerLib ol = newApprovedLibrary("Low Rated " + RUN.substring(0, 5));
        for (int i = 0; i < 3; i++) {
            Review r = new Review();
            r.setLibraryId(ol.libraryId());
            r.setBookingId(900000L + i);
            r.setConsumerId("test-consumer-" + i);
            r.setConsumerName("Tester " + i);
            r.setRating(2);
            r.setText("Too noisy");
            mongo.insert(r);
        }
        JsonNode a = alertFor("Low Rated " + RUN.substring(0, 5));
        assertTrue(a != null && a.path("title").asText().contains("rated"), "alert: " + a);
    }

    // ---------------------------------------------------------------- jobs and online payments

    @Test
    @DisplayName("TC-JOB-001 / TC-RZP-006 · Online booking left unpaid for 20+ minutes is cancelled and its seat freed")
    void expireUnpaid() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        long id = b.path("id").asLong();
        jdbc.update("update bookings set payment_mode = 'ONLINE', paid = ?, created_at = ? where id = ?", false, System.currentTimeMillis() - 25 * 60_000L, id);
        payments.expireUnpaidOnlineBookings();
        assertEquals("CANCELLED", get("/api/bookings/mine", s.token()).body().get(0).path("status").asText());
        assertEquals(0, count("select count(*) from seat_holds where booking_id = ?", id));
        assertTrue(get("/api/notifications", s.token()).raw().contains("Booking released"));
    }

    @Test
    @DisplayName("TC-JOB-002 · A paid online booking (or one under 20 minutes old) is not cancelled")
    void paidNotExpired() {
        Account s = newStudent();
        JsonNode paidB = bookAnywhere(s, null);
        JsonNode freshB = bookAnywhere(s, null);
        jdbc.update("update bookings set payment_mode = 'ONLINE', paid = ?, created_at = ? where id = ?", true, System.currentTimeMillis() - 60 * 60_000L, paidB.path("id").asLong());
        jdbc.update("update bookings set payment_mode = 'ONLINE', paid = ?, created_at = ? where id = ?", false, System.currentTimeMillis() - 5 * 60_000L, freshB.path("id").asLong());
        payments.expireUnpaidOnlineBookings();
        for (JsonNode x : get("/api/bookings/mine", s.token()).body()) assertEquals("CONFIRMED", x.path("status").asText());
    }

    @Test
    @DisplayName("TC-CAN-007 · Cancelling an online-paid booking lists a refund for the admin")
    void onlinePaidCancelled() {
        Account s = newStudent();
        JsonNode b = bookAnywhere(s, null);
        jdbc.update("update bookings set payment_mode = 'ONLINE', paid = ?, paid_at = ? where id = ?", true, System.currentTimeMillis(), b.path("id").asLong());
        Res c = post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token());
        expectStatus(c, 200);
        assertEquals(b.path("amount").asInt(), c.body().path("refundAmount").asInt());
        assertEquals(0, walletBalance(s), "online refunds go back to the card / UPI, not the wallet");
        assertTrue(get("/api/admin/refunds", adminToken()).raw().contains(b.path("code").asText()));
    }

    // ---------------------------------------------------------------- study

    @Test
    @DisplayName("TC-STD-009 · Achievements unlock (10 hours of focus unlocks Deep focus)")
    void achievements() {
        Account s = newStudent();
        JsonNode before = get("/api/consumer/study", s.token()).body();
        for (JsonNode a : before.path("achievements")) if (a.path("key").asText().equals("focus-10h")) assertTrue(!a.path("unlocked").asBoolean());
        expectStatus(post("/api/consumer/study/sessions", map("minutes", 600, "label", "Revision"), s.token()), 200);
        boolean unlocked = false;
        for (JsonNode a : get("/api/consumer/study", s.token()).body().path("achievements")) {
            if (a.path("key").asText().equals("focus-10h")) unlocked = a.path("unlocked").asBoolean();
        }
        assertTrue(unlocked);
    }

    // ---------------------------------------------------------------- database

    @Test
    @DisplayName("TC-DB-006 · Optimistic locking: a stale copy of a booking cannot overwrite a newer change")
    void optimisticLocking() {
        JsonNode b = bookAnywhere(newStudent(), null);
        long id = b.path("id").asLong();
        Booking first = bookingRepo.findById(id).orElseThrow();
        Booking stale = bookingRepo.findById(id).orElseThrow();
        first.setPaid(true);
        bookingRepo.save(first);
        stale.setStatus(BookingStatus.CANCELLED);
        assertThrows(OptimisticLockingFailureException.class, () -> bookingRepo.save(stale));
        assertEquals(BookingStatus.CONFIRMED, bookingRepo.findById(id).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("TC-DB-008 · Start-up upgrade restores missing seat holds and the unique index (safe to run again)")
    void schemaUpgrade() {
        JsonNode b = bookAnywhere(newStudent(), null);
        long id = b.path("id").asLong();
        int holds = count("select count(*) from seat_holds where booking_id = ?", id);
        jdbc.update("delete from seat_holds where booking_id = ?", id);
        // on PostgreSQL the index belongs to a table constraint from the migration and cannot be dropped
        if (!POSTGRES) jdbc.execute("DROP INDEX IF EXISTS ux_seat_holds_seat_day_part");
        upgrades.run();
        upgrades.run();
        assertEquals(holds, count("select count(*) from seat_holds where booking_id = ?", id));
        assertEquals(1, count(POSTGRES
                ? "select count(*) from pg_indexes where indexname = 'ux_seat_holds_seat_day_part'"
                : "select count(*) from sqlite_master where type = 'index' and name = 'ux_seat_holds_seat_day_part'"));
    }

    // ---------------------------------------------------------------- two users at once / load

    @Test
    @DisplayName("TC-CON-004 · Cancel and check-in at the same moment: only one wins")
    void cancelVersusCheckIn() throws Exception {
        String slot = slotNow();
        OwnerLib ol = newApprovedLibrary("Race Desk " + RUN);
        Account s = newStudent();
        JsonNode b = book(s, ol.libraryId(), ownerSeatIds(ol).get(0), date(0), slot, null);
        AtomicInteger turn = new AtomicInteger();
        List<Res> results = race(2, () -> turn.getAndIncrement() == 0
                ? post("/api/bookings/" + b.path("id").asLong() + "/cancel", null, s.token())
                : post("/api/owner/bookings/" + b.path("code").asText() + "/check-in", null, ol.owner().token()));
        assertEquals(1, results.stream().filter(r -> r.status() == 200).count(), "exactly one succeeds: " + results);
        String status = get("/api/bookings/mine", s.token()).body().get(0).path("status").asText();
        assertTrue(status.equals("CANCELLED") || status.equals("CHECKED_IN"), status);
    }

    @Test
    @DisplayName("TC-PRF-003 · Main API calls answer within 1.5 seconds")
    void responseTime() {
        Account s = newStudent();
        long lib = sampleLibrary(READING_ROOM).path("id").asLong();
        get("/api/libraries/" + lib, null);   // warm up
        String[] paths = {"/api/libraries/nearby?lat=" + BASE_LAT + "&lng=" + BASE_LNG + "&radiusKm=10", "/api/libraries/" + lib,
                "/api/libraries/" + lib + "/availability?date=" + nextDate() + "&slot=EVENING&days=1", "/api/bookings/mine"};
        for (String p : paths) {
            long t = System.nanoTime();
            expectStatus(get(p, s.token()), 200);
            long ms = (System.nanoTime() - t) / 1_000_000;
            assertTrue(ms < 1500, p + " took " + ms + " ms");
        }
    }

    @Test
    @DisplayName("TC-PRF-004 · 50 students booking different seats at once: all succeed, no double booking")
    void fiftyUsers() throws Exception {
        String d = date(29);
        List<long[]> targets = new ArrayList<>();
        for (String name : new String[]{READING_ROOM, SILENT_SHELF}) {
            long lib = sampleLibrary(name).path("id").asLong();
            for (JsonNode seat : seats(lib, d, "EVENING", 1)) {
                if (seat.path("active").asBoolean() && !seat.path("booked").asBoolean() && targets.size() < 50) {
                    targets.add(new long[]{lib, seat.path("id").asLong()});
                }
            }
        }
        assertEquals(50, targets.size(), "need 50 free seats");
        List<Account> students = new ArrayList<>();
        for (int i = 0; i < 50; i++) students.add(newStudent());
        AtomicInteger next = new AtomicInteger();
        List<Res> results = race(50, () -> {
            int i = next.getAndIncrement();
            return tryBook(students.get(i), targets.get(i)[0], targets.get(i)[1], d, "EVENING", null);
        });
        long ok = results.stream().filter(r -> r.status() == 200).count();
        assertEquals(50, ok, "all 50 bookings succeed: " + results.stream().filter(r -> r.status() != 200).map(Res::raw).toList());
        assertEquals(0, count("select count(*) from (select seat_id, date, part from seat_holds group by seat_id, date, part having count(*) > 1) dup"));
    }
}
