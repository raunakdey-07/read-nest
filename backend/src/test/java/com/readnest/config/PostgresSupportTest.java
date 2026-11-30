package com.readnest.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Choosing the SQL database: SQLite on a laptop, PostgreSQL when DB_URL / DATABASE_URL say so. */
@DisplayName("PostgreSQL switch (SCL)")
class PostgresSupportTest {

    @Test
    @DisplayName("TC-SCL-007 · A cloud DATABASE_URL (postgres://user:pass@host/db) becomes JDBC settings")
    void parsesDatabaseUrl() {
        Map<String, String> p = PostgresSupport.fromDatabaseUrl("postgres://rn_user:s%40cret@dpg-abc.singapore-postgres.render.com/readnest?sslmode=require");
        assertEquals("jdbc:postgresql://dpg-abc.singapore-postgres.render.com:5432/readnest?sslmode=require", p.get("url"));
        assertEquals("rn_user", p.get("username"));
        assertEquals("s@cret", p.get("password"));
        assertEquals("jdbc:postgresql://db:6543/x", PostgresSupport.fromDatabaseUrl("postgresql://u:p@db:6543/x").get("url"));
        assertNull(PostgresSupport.fromDatabaseUrl("mysql://u:p@db/x"));
        assertNull(PostgresSupport.fromDatabaseUrl(null));
    }

    @Test
    @DisplayName("TC-SCL-008 · No database setting = SQLite as before")
    void sqliteByDefault() {
        MockEnvironment env = new MockEnvironment();
        new DatabaseEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertNull(env.getProperty("spring.flyway.enabled"));
        assertFalse(PostgresSupport.isPostgres("jdbc:sqlite:./data/readnest.db"));
    }

    @Test
    @DisplayName("TC-SCL-009 · DB_URL with PostgreSQL switches on PostgreSQL, Flyway and schema validation")
    void postgresFromDbUrl() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost:5432/readnest")
                .withProperty("DB_USER", "rn").withProperty("DB_PASSWORD", "pw");
        new DatabaseEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertEquals("jdbc:postgresql://localhost:5432/readnest", env.getProperty("spring.datasource.url"));
        assertEquals("rn", env.getProperty("spring.datasource.username"));
        assertEquals("org.hibernate.dialect.PostgreSQLDialect", env.getProperty("spring.jpa.database-platform"));
        assertEquals("validate", env.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("true", env.getProperty("spring.flyway.enabled"));
        assertEquals("10", env.getProperty("spring.datasource.hikari.maximum-pool-size"));
        assertEquals("false", env.getProperty("app.backup.enabled"));
    }

    @Test
    @DisplayName("TC-SCL-010 · DATABASE_URL from Render / Heroku / Railway works too")
    void postgresFromDatabaseUrl() {
        MockEnvironment env = new MockEnvironment().withProperty("DATABASE_URL", "postgres://a:b@host:5432/readnest");
        new DatabaseEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertEquals("jdbc:postgresql://host:5432/readnest", env.getProperty("spring.datasource.url"));
        assertEquals("a", env.getProperty("spring.datasource.username"));
        assertTrue(PostgresSupport.isPostgres(env.getProperty("spring.datasource.url")));
    }
}
