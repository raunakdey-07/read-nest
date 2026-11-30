package com.readnest.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Settings for running the SQL side on PostgreSQL (servers) instead of SQLite (laptop, tests).
 * Plain static methods, so they are easy to unit-test (PostgresSupportTest).
 */
public final class PostgresSupport {

    private PostgresSupport() {
    }

    public static boolean isPostgres(String jdbcUrl) {
        return jdbcUrl != null && jdbcUrl.trim().startsWith("jdbc:postgresql:");
    }

    /**
     * Turns a cloud-style address into JDBC form:
     *   postgres://user:pass@host:5432/readnest?sslmode=require
     *   -> url jdbc:postgresql://host:5432/readnest?sslmode=require, username user, password pass
     * Returns null when the text is not a postgres:// or postgresql:// address.
     */
    public static Map<String, String> fromDatabaseUrl(String databaseUrl) {
        if (databaseUrl == null) return null;
        String s = databaseUrl.trim();
        if (!s.startsWith("postgres://") && !s.startsWith("postgresql://")) return null;
        URI u = URI.create(s.replaceFirst("^postgres(ql)?://", "http://"));
        Map<String, String> out = new LinkedHashMap<>();
        String port = u.getPort() > 0 ? ":" + u.getPort() : ":5432";
        String query = u.getRawQuery() == null ? "" : "?" + u.getRawQuery();
        out.put("url", "jdbc:postgresql://" + u.getHost() + port + u.getRawPath() + query);
        String info = u.getRawUserInfo();
        if (info != null) {
            int colon = info.indexOf(':');
            out.put("username", decode(colon < 0 ? info : info.substring(0, colon)));
            if (colon >= 0) out.put("password", decode(info.substring(colon + 1)));
        }
        return out;
    }

    /** Everything that changes when the SQL database is PostgreSQL. */
    public static Map<String, Object> overrides(String jdbcUrl, String username, String password) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("spring.datasource.url", jdbcUrl);
        if (username != null) p.put("spring.datasource.username", username);
        if (password != null) p.put("spring.datasource.password", password);
        p.put("spring.datasource.driver-class-name", "org.postgresql.Driver");
        p.put("spring.datasource.hikari.maximum-pool-size", "${DB_POOL_SIZE:10}");
        p.put("spring.jpa.database-platform", "org.hibernate.dialect.PostgreSQLDialect");
        // the tables come from Flyway migrations (db/migration/postgresql); Hibernate only checks them
        p.put("spring.jpa.hibernate.ddl-auto", "validate");
        p.put("spring.flyway.enabled", "true");
        p.put("spring.flyway.locations", "classpath:db/migration/postgresql");
        p.put("spring.flyway.baseline-on-migrate", "true");
        // the database provider makes the backups (point-in-time recovery); VACUUM INTO is SQLite only
        p.put("app.backup.enabled", "false");
        return p;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }
}
