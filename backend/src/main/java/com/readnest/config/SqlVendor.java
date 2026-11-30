package com.readnest.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Which SQL database is in use: SQLite (laptop, tests) or PostgreSQL (servers). */
@Component
public class SqlVendor {

    private final boolean postgres;

    public SqlVendor(@Value("${spring.datasource.url:}") String url) {
        this.postgres = PostgresSupport.isPostgres(url);
    }

    public boolean postgres() {
        return postgres;
    }

    public String name() {
        return postgres ? "postgresql" : "sqlite";
    }
}
