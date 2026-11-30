package com.readnest.health;

import com.readnest.config.ProductionChecks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * GET /api/health  ->  tells you whether BOTH databases are reachable (SQL: SQLite or PostgreSQL, and MongoDB).
 * (The cloud platform can also use /actuator/health/liveness and /actuator/health/readiness.)
 * 200 when both are up, 503 when one is down (the cloud host uses this to restart a broken server).
 * On a real server (APP_ENV=prod) the error details are left out, so nothing internal leaks.
 */
@RestController
public class HealthController {

    private final JdbcTemplate jdbc;      // talks to SQLite (laptop) or PostgreSQL (server)
    private final MongoTemplate mongo;    // talks to MongoDB
    private final boolean prod;
    private final com.readnest.config.SqlVendor vendor;

    public HealthController(JdbcTemplate jdbc, MongoTemplate mongo, @Value("${app.env:dev}") String env,
                            com.readnest.config.SqlVendor vendor) {
        this.jdbc = jdbc;
        this.mongo = mongo;
        this.prod = ProductionChecks.isProd(env);
        this.vendor = vendor;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> out = new LinkedHashMap<>();
        boolean up = true;
        // "sql" is the same key on every server; "sqlite" / "postgresql" names the database in use
        String key = vendor.name();
        try {
            String v = jdbc.queryForObject(vendor.postgres() ? "select current_setting('server_version')" : "select sqlite_version()", String.class);
            String state = prod ? "UP" : "UP (version " + v + ")";
            out.put("sql", state);
            out.put(key, state);
        } catch (Exception e) {
            up = false;
            String state = prod ? "DOWN" : "DOWN: " + e.getMessage();
            out.put("sql", state);
            out.put(key, state);
        }
        try {
            mongo.executeCommand("{ ping: 1 }");
            out.put("mongodb", prod ? "UP" : "UP (database " + mongo.getDb().getName() + ")");
        } catch (Exception e) {
            up = false;
            out.put("mongodb", prod ? "DOWN" : "DOWN: " + e.getMessage());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", up ? "UP" : "DOWN");
        body.putAll(out);
        return ResponseEntity.status(up ? 200 : 503).body(body);
    }
}
