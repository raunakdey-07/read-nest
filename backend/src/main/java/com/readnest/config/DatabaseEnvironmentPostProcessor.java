package com.readnest.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;

import java.util.Map;

/**
 * Picks the SQL database at start-up:
 *   nothing set                          -> SQLite file (laptop, tests)
 *   DB_URL=jdbc:postgresql://host/db     -> PostgreSQL (+ DB_USER, DB_PASSWORD)
 *   DATABASE_URL=postgres://u:p@host/db  -> PostgreSQL (the form Render, Heroku and Railway give)
 * For PostgreSQL it also switches on Flyway migrations and schema validation (see PostgresSupport).
 */
public class DatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication app) {
        String url = env.getProperty("DB_URL");
        String user = env.getProperty("DB_USER");
        String pass = env.getProperty("DB_PASSWORD");
        if ((url == null || url.isBlank()) && env.getProperty("DATABASE_URL") != null) {
            Map<String, String> parsed = PostgresSupport.fromDatabaseUrl(env.getProperty("DATABASE_URL"));
            if (parsed != null) {
                url = parsed.get("url");
                if (user == null) user = parsed.get("username");
                if (pass == null) pass = parsed.get("password");
            }
        }
        if (!PostgresSupport.isPostgres(url)) return;
        MapPropertySource ours = new MapPropertySource("readnest-postgres", PostgresSupport.overrides(url, user, pass));
        MutablePropertySources sources = env.getPropertySources();
        // below the real environment variables (so they can still override), above application.properties
        if (sources.contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
            sources.addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, ours);
        } else {
            sources.addFirst(ours);
        }
    }
}
