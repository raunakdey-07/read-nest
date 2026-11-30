package com.readnest.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** The "remove demo libraries" start-up job, run on a small SQLite file of its own (MongoDB is mocked). */
@DisplayName("Demo library cleanup (DB)")
class SampleDataCleanerTest {

    @TempDir
    Path dir;

    private JdbcTemplate db() {
        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:sqlite:" + dir.resolve("clean.db").toString().replace('\\', '/'));
        ds.setDriverClassName("org.sqlite.JDBC");
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        jdbc.execute("create table staff_users (id integer primary key, email text)");
        jdbc.execute("create table libraries (id integer primary key, owner_id integer, name text)");
        for (String t : new String[]{"bookings", "seats", "coupons", "library_closures", "library_media"})
            jdbc.execute("create table " + t + " (id integer primary key, library_id integer)");
        for (String t : new String[]{"owner_kyc", "owner_bank"})
            jdbc.execute("create table " + t + " (id integer primary key, owner_id integer)");
        // demo owner 2 with a library, a seat and a booking; a real owner 9 with a library
        jdbc.update("insert into staff_users (id, email) values (2, 'owner2@readnest.local'), (9, 'real.owner@gmail.com')");
        jdbc.update("insert into libraries (id, owner_id, name) values (20, 2, 'Sample: Quiet Corner'), (90, 9, 'Real Library')");
        jdbc.update("insert into seats (library_id) values (20), (20), (90)");
        jdbc.update("insert into bookings (library_id) values (20), (90)");
        jdbc.update("insert into owner_kyc (owner_id) values (2), (9)");
        return jdbc;
    }

    private int count(JdbcTemplate jdbc, String sql) {
        Integer n = jdbc.queryForObject(sql, Integer.class);
        return n == null ? 0 : n;
    }

    @Test
    @DisplayName("TC-DB-010 · remove-samples=true deletes only the demo owners, their libraries and data")
    void removesOnlyDemoData() {
        JdbcTemplate jdbc = db();
        MongoTemplate mongo = mock(MongoTemplate.class);
        new SampleDataCleaner(jdbc, mongo, true).run();

        assertEquals(0, count(jdbc, "select count(*) from staff_users where email like '%@readnest.local'"));
        assertEquals(0, count(jdbc, "select count(*) from libraries where id = 20"));
        assertEquals(0, count(jdbc, "select count(*) from seats where library_id = 20"));
        assertEquals(0, count(jdbc, "select count(*) from bookings where library_id = 20"));
        assertEquals(0, count(jdbc, "select count(*) from owner_kyc where owner_id = 2"));
        // the real owner's data is untouched
        assertEquals(1, count(jdbc, "select count(*) from libraries where id = 90"));
        assertEquals(1, count(jdbc, "select count(*) from seats where library_id = 90"));
        assertEquals(1, count(jdbc, "select count(*) from bookings where library_id = 90"));
        assertEquals(1, count(jdbc, "select count(*) from owner_kyc where owner_id = 9"));
        verify(mongo, atLeastOnce()).remove(any(Query.class), eq("reviews"));
    }

    @Test
    @DisplayName("TC-DB-010 · Running the cleanup twice is safe")
    void safeTwice() {
        JdbcTemplate jdbc = db();
        MongoTemplate mongo = mock(MongoTemplate.class);
        new SampleDataCleaner(jdbc, mongo, true).run();
        new SampleDataCleaner(jdbc, mongo, true).run();
        assertEquals(1, count(jdbc, "select count(*) from libraries"));
    }

    @Test
    @DisplayName("TC-DB-010 · remove-samples=false leaves everything")
    void offDoesNothing() {
        JdbcTemplate jdbc = db();
        MongoTemplate mongo = mock(MongoTemplate.class);
        new SampleDataCleaner(jdbc, mongo, false).run();
        assertEquals(2, count(jdbc, "select count(*) from libraries"));
        verify(mongo, never()).remove(any(Query.class), any(String.class));
    }
}
