package com.readnest.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.readnest.auth.EmailSender;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The whole backend started the way it runs for real users: APP_ENV=prod, its own admin port,
 * the first admin from ADMIN_EMAIL / ADMIN_PASSWORD, backups switched on.
 * Like the other API tests it uses a throwaway SQLite file and MongoDB database (needs MongoDB running).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("G1 · Real-server mode: prod settings and the admin port (PRD, PORT, BAK)")
class G1_ProductionModeTest {

    static final String RUN = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    static final Path TMP = Path.of(System.getProperty("java.io.tmpdir"), "readnest-prodtest-" + RUN);
    static final String MONGO_DB = "readnest_prodtest_" + RUN;
    static final String PG_SCHEMA = "rn_prodtest_" + RUN;
    static final int ADMIN_PORT = freePort();
    static final String ADMIN_EMAIL = "first.admin@example.com";
    static final String ADMIN_PASSWORD = "FirstAdmin2026Kolkata";
    /** a strong random login-token secret, as Render generates it */
    static final String JWT = java.util.Base64.getEncoder().encodeToString((RUN + "-prod-secret-0123456789abcdefghijklmnop").getBytes());

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final AtomicInteger IP = new AtomicInteger(10);

    @LocalServerPort
    int port;

    @MockBean
    EmailSender emailSender;

    private static int freePort() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @BeforeAll
    static void needsMongo() {
        boolean up;
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress("localhost", 27017), 1500);
            up = true;
        } catch (IOException e) {
            up = false;
        }
        Assumptions.assumeTrue(up, "Skipped: MongoDB is not running on localhost:27017.");
    }

    @DynamicPropertySource
    static void prodSettings(DynamicPropertyRegistry r) throws IOException {
        Files.createDirectories(TMP.resolve("uploads"));
        if (ApiTestBase.POSTGRES) {
            String url = ApiTestBase.PG_URL + (ApiTestBase.PG_URL.contains("?") ? "&" : "?") + "currentSchema=" + PG_SCHEMA;
            com.readnest.config.PostgresSupport.overrides(url, System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"))
                    .forEach((k, v) -> r.add(k, () -> v));
            r.add("spring.flyway.schemas", () -> PG_SCHEMA);
            r.add("app.backup.enabled", () -> false);
        } else {
            r.add("spring.datasource.url", () -> "jdbc:sqlite:" + TMP.resolve("readnest-prod.db").toString().replace('\\', '/'));
        }
        r.add("app.crypto.kyc-key", () -> java.util.Base64.getEncoder().encodeToString("prod-test-key-0123456789abcdefgh".getBytes()));
        r.add("spring.data.mongodb.uri", () -> "mongodb://localhost:27017/" + MONGO_DB + "?serverSelectionTimeoutMS=5000");
        r.add("spring.data.mongodb.database", () -> MONGO_DB);
        r.add("app.upload-dir", () -> TMP.resolve("uploads").toString());
        r.add("app.env", () -> "prod");
        r.add("app.jwt.secret", () -> JWT);
        r.add("app.admin-port", () -> ADMIN_PORT);
        r.add("app.admin.invite-code", () -> "READNEST-ADMIN-2026");   // the default: admin sign-up must be closed
        r.add("app.bootstrap.admin-email", () -> ADMIN_EMAIL);
        r.add("app.bootstrap.admin-password", () -> ADMIN_PASSWORD);
        if (!ApiTestBase.POSTGRES) r.add("app.backup.enabled", () -> true);
        r.add("app.backup.dir", () -> TMP.resolve("backups").toString());
    }

    @AfterAll
    static void cleanUp() {
        // this app used its own production KYC key; the other test classes share an app started with the development key
        com.readnest.crypto.FieldCrypto.useKey(com.readnest.crypto.FieldCrypto.DEV_KEY);
        try (com.mongodb.client.MongoClient c = com.mongodb.client.MongoClients.create("mongodb://localhost:27017/?serverSelectionTimeoutMS=3000")) {
            c.getDatabase(MONGO_DB).drop();
        } catch (Exception ignored) {
            // MongoDB already stopped
        }
        // the SQLite file stays open until the JVM ends, so the folder is removed at exit
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try (Stream<Path> s = Files.walk(TMP)) {
                s.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
            } catch (IOException ignored) {
                // already gone
            }
        }));
    }

    // ------------------------------------------------------------------ helpers

    record Res(int status, JsonNode body) {
        String msg() { return body == null ? "" : body.path("message").asText(""); }
    }

    private Res call(int onPort, String method, String path, Object body, String token) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + onPort + path))
                    .header("X-Forwarded-For", "10.9.0." + IP.incrementAndGet());   // own rate-limit bucket per call
            if (token != null) b.header("Authorization", "Bearer " + token);
            if (body == null) b.method(method, HttpRequest.BodyPublishers.noBody());
            else b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
            HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json = null;
            try { json = res.body().isBlank() ? null : JSON.readTree(res.body()); } catch (Exception ignored) { /* not JSON */ }
            return new Res(res.statusCode(), json);
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private Res login(int onPort, String role, String email, String password) {
        return call(onPort, "POST", "/api/auth/login", map("role", role, "email", email, "password", password), null);
    }

    private String adminToken() {
        Res r = login(port, "ADMIN", ADMIN_EMAIL, ADMIN_PASSWORD);
        assertEquals(200, r.status(), "first admin can log in: " + r.msg());
        return r.body().path("token").asText();
    }

    private String register(String role, String adminCode) {
        String email = role.toLowerCase() + "." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        Res r = call(port, "POST", "/api/auth/register", map("role", role, "name", "Prod Tester", "email", email,
                "password", "Test@12345", "phone", "9876543210", "city", "Kolkata", "lat", 22.57, "lng", 88.36,
                "adminCode", adminCode), null);
        return r.status() == 200 ? r.body().path("token").asText() : "HTTP " + r.status() + " " + r.msg();
    }

    // ------------------------------------------------------------------ real-server rules

    @Test
    @DisplayName("TC-PRD-008 · Real server: none of the demo logins exist")
    void noDemoAccounts() {
        assertEquals(401, login(port, "ADMIN", "admin@readnest.local", "Admin@123").status());
        assertEquals(401, login(port, "LIBRARIAN", "owner@readnest.local", "Owner@123").status());
        assertEquals(401, login(port, "CONSUMER", "student@readnest.local", "Student@123").status());
    }

    @Test
    @DisplayName("TC-PRD-009 · Real server: the first admin from ADMIN_EMAIL / ADMIN_PASSWORD can log in")
    void firstAdmin() {
        Res me = call(port, "GET", "/api/me", null, adminToken());
        assertEquals(200, me.status());
        assertEquals(ADMIN_EMAIL, me.body().path("email").asText());
        assertEquals("ADMIN", me.body().path("role").asText());
    }

    @Test
    @DisplayName("TC-PRD-010 · Real server: admin sign-up with the default invite code is refused")
    void adminSignupClosed() {
        String r = register("ADMIN", "READNEST-ADMIN-2026");
        assertTrue(r.startsWith("HTTP 403"), r);
        assertTrue(r.contains("Admin sign-up is closed"), r);
    }

    @Test
    @DisplayName("TC-PRD-011 · Real server: students and library owners can still sign up and log in")
    void othersSignUp() {
        assertFalse(register("CONSUMER", null).startsWith("HTTP"), "student sign-up works");
        assertFalse(register("LIBRARIAN", null).startsWith("HTTP"), "owner sign-up works");
    }

    @Test
    @DisplayName("TC-PRD-012 · Real server: the health check shows UP/DOWN only, no versions or database names")
    void healthHidesDetails() {
        Res r = call(port, "GET", "/api/health", null, null);
        assertEquals(200, r.status());
        assertEquals("UP", r.body().path("status").asText());
        assertEquals("UP", r.body().path("sql").asText());
        assertEquals("UP", r.body().path("mongodb").asText());
    }

    @Test
    @DisplayName("TC-BAK-004 · Real server: a database backup is made when the server starts")
    void backupAtStart() {
        Assumptions.assumeFalse(ApiTestBase.POSTGRES, "PostgreSQL servers are backed up by the database provider");
        File[] files = TMP.resolve("backups").toFile().listFiles((d, n) -> n.startsWith("readnest-") && n.endsWith("-start.db"));
        assertNotNull(files, "backups folder exists");
        assertTrue(files.length >= 1, "a start-up backup file is there");
        assertTrue(files[0].length() > 0);
    }

    // ------------------------------------------------------------------ admin port on a real server

    @Test
    @DisplayName("TC-PORT-017 · Running server: the admin API answers 404 on the main port, even for an admin")
    void adminApiNotOnMainPort() {
        Res r = call(port, "GET", "/api/admin/settings", null, adminToken());
        assertEquals(404, r.status());
    }

    @Test
    @DisplayName("TC-PORT-018 · Running server: the admin API works on the admin port")
    void adminApiOnAdminPort() {
        Res r = call(ADMIN_PORT, "GET", "/api/admin/settings", null, adminToken());
        assertEquals(200, r.status(), r.msg());
        assertTrue(r.body().has("commissionPercent"));
    }

    @Test
    @DisplayName("TC-PORT-019 · Running server: login, profile and public pages work on the admin port too")
    void adminPortServesTheRest() {
        Res login = login(ADMIN_PORT, "ADMIN", ADMIN_EMAIL, ADMIN_PASSWORD);
        assertEquals(200, login.status());
        String token = login.body().path("token").asText();
        assertEquals(200, call(ADMIN_PORT, "GET", "/api/me", null, token).status());
        assertEquals(200, call(ADMIN_PORT, "GET", "/api/health", null, null).status());
    }

    @Test
    @DisplayName("TC-PORT-020 · Running server: the admin port is no back door (no login = 401, owner = 403)")
    void adminPortStillChecksLogin() {
        assertEquals(401, call(ADMIN_PORT, "GET", "/api/admin/settings", null, null).status());
        String owner = register("LIBRARIAN", null);
        assertEquals(403, call(ADMIN_PORT, "GET", "/api/admin/settings", null, owner).status());
        String student = register("CONSUMER", null);
        assertEquals(403, call(ADMIN_PORT, "GET", "/api/admin/stats", null, student).status());
    }
}
