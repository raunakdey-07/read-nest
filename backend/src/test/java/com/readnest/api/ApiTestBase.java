package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.readnest.auth.EmailSender;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/**
 * Base for every API test.
 *
 * SAFETY: your real data is never touched.
 *  - SQLite: a brand-new file in your temp folder (readnest-test-XXXX/readnest-test.db)
 *  - MongoDB: a brand-new database "readnest_test_XXXX" on localhost, dropped when the tests finish
 *  - uploads: a temp folder, Razorpay and SMTP switched off, emails captured instead of sent
 *
 * Needs: MongoDB running on localhost:27017 (same as when you run the app).
 * Each test's name starts with its ID from the test-case sheet, e.g. "TC-LOG-004".
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class ApiTestBase {

    static final String RUN = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    static final Path TMP = Path.of(System.getProperty("java.io.tmpdir"), "readnest-test-" + RUN);
    static final String MONGO_DB = "readnest_test_" + RUN;
    static final double BASE_LAT = 22.5726, BASE_LNG = 88.3639;   // app.seed.lat / lng

    /**
     * Normally the tests use SQLite (like your laptop). The cloud check (GitHub Actions, or you with Docker) can
     * run the SAME tests against the server setup by setting:
     *   TEST_DB_URL=jdbc:postgresql://localhost:5432/readnest  (+ TEST_DB_USER, TEST_DB_PASSWORD)  -> PostgreSQL + Flyway
     *   TEST_REDIS_URL=redis://localhost:6379                                                      -> rate limits in Redis
     *   TEST_S3_ENDPOINT=http://localhost:9000 (+ TEST_S3_BUCKET, TEST_S3_ACCESS_KEY, TEST_S3_SECRET_KEY) -> files in MinIO/S3
     * Each run gets its own PostgreSQL schema "rn_test_XXXX", dropped at the end.
     */
    static final String PG_URL = System.getenv("TEST_DB_URL");
    static final boolean POSTGRES = com.readnest.config.PostgresSupport.isPostgres(PG_URL);
    static final String PG_SCHEMA = "rn_test_" + RUN;

    static {
        removeOldTestFolders();
        Runtime.getRuntime().addShutdownHook(new Thread(ApiTestBase::cleanUp));
    }

    /**
     * The KYC encryption key is one value per JVM (FieldCrypto). G1_ProductionModeTest starts a second app with its own
     * production key, so every API test class switches back to the development key this shared app was started with.
     */
    @BeforeAll
    static void developmentKycKey() {
        com.readnest.crypto.FieldCrypto.useKey(com.readnest.crypto.FieldCrypto.DEV_KEY);
    }

    /** No MongoDB on this computer: skip the API tests with a clear message instead of failing. */
    @BeforeAll
    static void needsMongo() {
        boolean up;
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress("localhost", 27017), 1500);
            up = true;
        } catch (IOException e) {
            up = false;
        }
        Assumptions.assumeTrue(up, "Skipped: MongoDB is not running on localhost:27017. Start MongoDB, then run the API tests again.");
    }

    @DynamicPropertySource
    static void isolatedDatabases(DynamicPropertyRegistry r) {
        try {
            Files.createDirectories(TMP.resolve("uploads"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (POSTGRES) {
            String url = PG_URL + (PG_URL.contains("?") ? "&" : "?") + "currentSchema=" + PG_SCHEMA;
            com.readnest.config.PostgresSupport.overrides(url, System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"))
                    .forEach((k, v) -> r.add(k, () -> v));
            r.add("spring.flyway.schemas", () -> PG_SCHEMA);   // Flyway creates the schema and its tables
        } else {
            r.add("spring.datasource.url", () -> "jdbc:sqlite:" + TMP.resolve("readnest-test.db").toString().replace('\\', '/'));
        }
        String redis = System.getenv("TEST_REDIS_URL");
        if (redis != null && !redis.isBlank()) r.add("app.redis.url", () -> redis);
        String s3 = System.getenv("TEST_S3_ENDPOINT");
        if (s3 != null && !s3.isBlank()) {
            r.add("app.storage.type", () -> "s3");
            r.add("app.storage.s3.endpoint", () -> s3);
            r.add("app.storage.s3.bucket", () -> System.getenv().getOrDefault("TEST_S3_BUCKET", "readnest-test"));
            r.add("app.storage.s3.region", () -> "us-east-1");
            r.add("app.storage.s3.access-key", () -> System.getenv().getOrDefault("TEST_S3_ACCESS_KEY", "minioadmin"));
            r.add("app.storage.s3.secret-key", () -> System.getenv().getOrDefault("TEST_S3_SECRET_KEY", "minioadmin"));
            r.add("app.storage.s3.prefix", () -> "test-" + RUN);
        }
        r.add("spring.data.mongodb.uri", () -> "mongodb://localhost:27017/" + MONGO_DB + "?serverSelectionTimeoutMS=5000");
        r.add("spring.data.mongodb.database", () -> MONGO_DB);   // never the real "readnest" database
        r.add("app.upload-dir", () -> TMP.resolve("uploads").toString());
    }

    @LocalServerPort
    protected int port;

    /** Emails are captured here instead of being sent (so tests can read login codes). */
    @MockBean
    protected EmailSender emailSender;

    protected static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final AtomicInteger DAY = new AtomicInteger();
    private static final Map<String, String> TOKENS = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ HTTP

    public record Res(int status, JsonNode body, String raw, HttpHeaders headers) {
        public String msg() {
            return body == null ? "" : body.path("message").asText("");
        }

        public long id() {
            return body.path("id").asLong();
        }
    }

    protected Res call(String method, String path, Object body, String token) {
        return call(method, path, body, token, Map.of());
    }

    protected Res call(String method, String path, Object body, String token, Map<String, String> headers) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
            if (token != null) b.header("Authorization", "Bearer " + token);
            headers.forEach(b::header);
            if (body == null) {
                b.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                String s = body instanceof String str ? str : JSON.writeValueAsString(body);
                b.header("Content-Type", "application/json");
                b.method(method, HttpRequest.BodyPublishers.ofString(s));
            }
            return send(b.build());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    protected Res send(HttpRequest req) {
        try {
            HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode node = null;
            String raw = r.body() == null ? "" : r.body();
            if (!raw.isBlank() && (raw.startsWith("{") || raw.startsWith("["))) {
                try {
                    node = JSON.readTree(raw);
                } catch (IOException ignored) {
                    // not JSON (e.g. a CSV report)
                }
            }
            return new Res(r.statusCode(), node, raw, r.headers());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected Res get(String path, String token) { return call("GET", path, null, token); }
    protected Res post(String path, Object body, String token) { return call("POST", path, body, token); }
    protected Res put(String path, Object body, String token) { return call("PUT", path, body, token); }
    protected Res patch(String path, Object body, String token) { return call("PATCH", path, body, token); }
    protected Res delete(String path, String token) { return call("DELETE", path, null, token); }

    /** POST as if from another computer (own IP), so per-IP limits of one test don't affect another. */
    protected Res postFrom(String ip, String path, Object body) {
        return call("POST", path, body, null, Map.of("X-Forwarded-For", ip));
    }

    /** A made-up IP address that no other test uses. */
    protected static String newIp() {
        int n = SEQ.incrementAndGet();
        return "10." + (n / 65536 % 256) + "." + (n / 256 % 256) + "." + (n % 256);
    }

    public record FilePart(String field, String filename, String contentType, byte[] bytes) {}

    protected Res multipart(String path, Map<String, String> fields, List<FilePart> files, String token) {
        String boundary = "----readnest" + UUID.randomUUID();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            for (Map.Entry<String, String> f : fields.entrySet()) {
                out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + f.getKey() + "\"\r\n\r\n"
                        + f.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
            }
            for (FilePart f : files) {
                out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + f.field() + "\"; filename=\""
                        + f.filename() + "\"\r\nContent-Type: " + f.contentType() + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                out.write(f.bytes());
                out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()));
        if (token != null) b.header("Authorization", "Bearer " + token);
        return send(b.build());
    }

    /** A Map that allows null values, in the order given: map("a", 1, "b", null) */
    protected static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    // ------------------------------------------------------------------ assertions

    protected static void expectStatus(Res r, int status) {
        assertEquals(status, r.status(), () -> "Expected HTTP " + status + " but got " + r.status() + ": " + r.raw());
    }

    protected static void expectOk(Res r) {
        assertTrue(r.status() >= 200 && r.status() < 300, () -> "Expected success but got HTTP " + r.status() + ": " + r.raw());
    }

    /** Checks the status and that the error message contains the given words. */
    protected static void expectError(Res r, int status, String messagePart) {
        expectStatus(r, status);
        assertTrue(r.msg().contains(messagePart),
                () -> "Expected the message to contain \"" + messagePart + "\" but it was \"" + r.msg() + "\"");
    }

    /** Status must be one of these (e.g. 401 or 403 - both mean "not allowed"). */
    protected static void expectStatusIn(Res r, int... statuses) {
        for (int s : statuses) if (r.status() == s) return;
        throw new AssertionError("Unexpected HTTP " + r.status() + ": " + r.raw());
    }

    // ------------------------------------------------------------------ accounts

    public record Account(String id, String email, String password, String token, String role) {}

    protected static String uniqueEmail(String prefix) {
        return prefix + "." + RUN + "." + SEQ.incrementAndGet() + "@test.readnest.in";
    }

    protected Account register(String role, String name) {
        String email = uniqueEmail(role.toLowerCase());
        Res r = post("/api/auth/register", map("role", role, "name", name, "email", email, "password", "Test@123",
                "phone", "9876543210", "city", "Kolkata", "lat", BASE_LAT, "lng", BASE_LNG,
                "adminCode", "ADMIN".equals(role) ? "READNEST-ADMIN-2026" : null), null);
        expectStatus(r, 200);
        return new Account(r.body().path("user").path("id").asText(), email, "Test@123",
                r.body().path("token").asText(), role);
    }

    protected Account newStudent() { return register("CONSUMER", "Test Student"); }
    protected Account newOwner() { return register("LIBRARIAN", "Test Owner"); }

    protected String login(String role, String email, String password) {
        Res r = post("/api/auth/login", map("role", role, "email", email, "password", password), null);
        expectStatus(r, 200);
        return r.body().path("token").asText();
    }

    /** Seeded admin (logged in once per run: the login limit is 10 tries per 15 minutes). */
    protected String adminToken() {
        return TOKENS.computeIfAbsent("admin", k -> login("ADMIN", "admin@readnest.local", "Admin@123"));
    }

    /** Last 6-digit code "emailed" to this address (emails are captured, not sent). */
    protected String lastCodeSentTo(String email) {
        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        verify(emailSender, atLeastOnce()).send(eq(email.toLowerCase()), subject.capture(), anyString());
        List<String> all = subject.getAllValues();
        Matcher m = Pattern.compile("(\\d{6})").matcher(all.get(all.size() - 1));
        assertTrue(m.find(), "No 6-digit code in the email subject: " + all);
        return m.group(1);
    }

    // ------------------------------------------------------------------ libraries & bookings

    /** One of the three approved sample libraries the test profile seeds (seats A1-D6, W1-W4, maybe E1-E4). */
    protected JsonNode sampleLibrary(String name) {
        Res r = get("/api/libraries/nearby?q=" + java.net.URLEncoder.encode(name, StandardCharsets.UTF_8), null);
        expectStatus(r, 200);
        for (JsonNode l : r.body()) if (name.equals(l.path("name").asText())) return l;
        throw new AssertionError("Sample library not found: " + name + " in " + r.raw());
    }

    protected static final String READING_ROOM = "The Reading Room";        // Rs 60/h, coupon EXAM20 (20%, max 300), cubicles
    protected static final String SILENT_SHELF = "Silent Shelf Study Hub";  // Rs 35/h, coupon FIRST10 (10%, max 100)
    protected static final String NIGHT_OWL = "Night Owl 24x7 Library";     // Rs 50/h, coupon EXAM20

    protected static String date(int daysFromToday) {
        return LocalDate.now().plusDays(daysFromToday).toString();
    }

    /** A different future date (2-28 days ahead) for each call, so tests don't fight over seats. */
    protected static String nextDate() {
        return date(2 + DAY.getAndIncrement() % 27);
    }

    protected JsonNode seats(long libraryId, String date, String slot, int days) {
        Res r = get("/api/libraries/" + libraryId + "/availability?date=" + date + "&slot=" + slot + "&days=" + days, null);
        expectStatus(r, 200);
        return r.body();
    }

    /** First free, active seat of this type (null type = any) for the date and slot. */
    protected long freeSeat(long libraryId, String date, String slot, String type) {
        return freeSeat(libraryId, date, slot, type, 1);
    }

    protected long freeSeat(long libraryId, String date, String slot, String type, int days) {
        for (JsonNode s : seats(libraryId, date, slot, days)) {
            if (s.path("active").asBoolean() && !s.path("booked").asBoolean()
                    && (type == null || type.equals(s.path("type").asText()))) return s.path("id").asLong();
        }
        throw new AssertionError("No free " + type + " seat in library " + libraryId + " on " + date + " " + slot);
    }

    protected Map<String, Object> bookingBody(long libraryId, long seatId, String date, String slot, String mode,
                                              Integer days, String coupon) {
        return map("libraryId", libraryId, "seatId", seatId, "date", date, "slot", slot,
                "paymentMode", mode, "days", days, "couponCode", coupon);
    }

    protected Res tryBook(Account s, long libraryId, long seatId, String date, String slot, String mode) {
        return post("/api/bookings", bookingBody(libraryId, seatId, date, slot, mode, 1, null), s.token());
    }

    protected JsonNode book(Account s, long libraryId, long seatId, String date, String slot, String mode) {
        Res r = tryBook(s, libraryId, seatId, date, slot, mode);
        expectStatus(r, 200);
        return r.body();
    }

    /** Books any free seat at a sample library on a fresh date. */
    protected JsonNode bookAnywhere(Account s, String mode) {
        long lib = sampleLibrary(SILENT_SHELF).path("id").asLong();
        String d = nextDate();
        return book(s, lib, freeSeat(lib, d, "MORNING", "STANDARD"), d, "MORNING", mode);
    }

    protected void topUp(Account s, int amount) {
        expectStatus(post("/api/consumer/wallet/topup", map("amount", amount), s.token()), 200);
    }

    protected int walletBalance(Account s) {
        Res r = get("/api/consumer/wallet", s.token());
        expectStatus(r, 200);
        return r.body().path("balance").asInt();
    }

    /** Wallet cashback the app gives for a wallet payment of this amount (admin setting, default 2%). */
    protected int cashback(int amount) {
        Res r = get("/api/admin/settings", adminToken());
        expectStatus(r, 200);
        return amount * r.body().path("walletCashbackPercent").asInt() / 100;
    }

    /** The slot running right now (for "today" tests). Skips the test at night when no slot is open. */
    protected static String slotNow() {
        int h = LocalTime.now().getHour();
        if (h >= 5 && h < 12) return "MORNING";
        if (h >= 12 && h < 17) return "AFTERNOON";
        if (h >= 17 && h < 22) return "EVENING";
        Assumptions.assumeTrue(false, "Skipped: no time slot is open right now (22:00-05:00). Run this test in the day.");
        return null;
    }

    // ------------------------------------------------------------------ owners

    /** A tiny valid PNG image for upload tests. */
    protected static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    protected static FilePart png(String field) {
        return new FilePart(field, field + ".png", "image/png", PNG);
    }

    protected Map<String, String> kycFields() {
        Map<String, String> f = new LinkedHashMap<>();
        f.put("fullName", "Test Owner");
        f.put("aadhaarNumber", "123412341234");
        f.put("panNumber", "ABCDE1234F");
        f.put("upiId", "testowner@okaxis");
        f.put("consent", "true");
        return f;
    }

    protected Res submitKyc(Account owner) {
        return multipart("/api/owner/kyc", kycFields(),
                List.of(png("aadhaarFile"), png("panFile"), png("upiQrFile")), owner.token());
    }

    /** Test libraries sit ~35 km from the sample ones, so "nearby" lists of the samples stay the same. */
    protected static final double TEST_LAT = BASE_LAT + 0.32, TEST_LNG = BASE_LNG + 0.05;

    protected Map<String, Object> libraryBody(String name) {
        return map("name", name, "description", "A calm test library", "address", "12 Park Street",
                "city", "Kolkata", "lat", TEST_LAT, "lng", TEST_LNG, "pricePerHour", 40,
                "openTime", "06:00", "closeTime", "22:00", "open24x7", false,
                "amenities", List.of("wifi", "ac"), "phone", "9876543210", "tourUrl", "",
                "weekDiscount", 10, "monthDiscount", 20, "rules", "Silence please",
                "peakPercent", 0, "peakSlot", "", "weekendPercent", 0);
    }

    public record OwnerLib(Account owner, long libraryId, double lat, double lng) {}

    /** Owner who submitted KYC and created a library (still PENDING). */
    protected OwnerLib newPendingLibrary(String name) {
        Account o = newOwner();
        expectStatus(submitKyc(o), 200);
        Res lib = post("/api/owner/libraries", libraryBody(name), o.token());
        expectStatus(lib, 200);
        return new OwnerLib(o, lib.id(), TEST_LAT, TEST_LNG);
    }

    /** Owner with a verified KYC, an APPROVED library and 10 seats (A1-A5, B1-B5). */
    protected OwnerLib newApprovedLibrary(String name) {
        OwnerLib ol = newPendingLibrary(name);
        expectStatus(post("/api/admin/kyc/" + ol.owner().id() + "/verify", null, adminToken()), 200);
        expectStatus(post("/api/owner/libraries/" + ol.libraryId() + "/seats/generate",
                map("rowStart", "A", "rows", 2, "cols", 5, "type", "STANDARD", "priceMultiplier", 1.0, "zone", "Main hall"),
                ol.owner().token()), 200);
        expectStatus(post("/api/admin/libraries/" + ol.libraryId() + "/approve", null, adminToken()), 200);
        return ol;
    }

    protected List<Long> ownerSeatIds(OwnerLib ol) {
        Res r = get("/api/owner/libraries/" + ol.libraryId() + "/seats", ol.owner().token());
        expectStatus(r, 200);
        List<Long> ids = new ArrayList<>();
        for (JsonNode s : r.body()) ids.add(s.path("id").asLong());
        return ids;
    }

    // ------------------------------------------------------------------ cleanup

    private static void cleanUp() {
        if (POSTGRES) {
            try (java.sql.Connection c = java.sql.DriverManager.getConnection(PG_URL, System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"));
                 java.sql.Statement st = c.createStatement()) {
                st.execute("drop schema if exists " + PG_SCHEMA + " cascade");
            } catch (Exception ignored) {
                // database already gone
            }
        }
        try (com.mongodb.client.MongoClient c = com.mongodb.client.MongoClients.create(
                "mongodb://localhost:27017/?serverSelectionTimeoutMS=3000")) {
            if (MONGO_DB.startsWith("readnest_test_")) c.getDatabase(MONGO_DB).drop();
        } catch (Exception ignored) {
            // MongoDB already stopped: nothing to clean
        }
        deleteFolder(TMP);
    }

    private static void removeOldTestFolders() {
        Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
        try (Stream<Path> s = Files.list(tmp)) {
            s.filter(p -> p.getFileName().toString().startsWith("readnest-test-")).forEach(ApiTestBase::deleteFolder);
        } catch (IOException ignored) {
            // temp folder not readable: skip
        }
    }

    private static void deleteFolder(Path dir) {
        if (!Files.exists(dir)) return;
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // file still open (Windows): removed on the next run
                }
            });
        } catch (IOException ignored) {
            // nothing to do
        }
    }
}
