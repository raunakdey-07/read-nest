package com.readnest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Removes the DEMO libraries (owner2/owner3/owner4@readnest.local and everything that belongs to them)
 * from an existing database. Your own owners, libraries, students and bookings are not touched.
 * Runs at start-up while app.seed.remove-samples=true. Safe to run many times.
 */
@Component
@Order(0)   // before DataSeeder
public class SampleDataCleaner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleDataCleaner.class);
    private static final List<String> SAMPLE_OWNERS =
            List.of("owner2@readnest.local", "owner3@readnest.local", "owner4@readnest.local");

    private final JdbcTemplate jdbc;
    private final MongoTemplate mongo;
    private final boolean enabled;

    public SampleDataCleaner(JdbcTemplate jdbc, MongoTemplate mongo,
                             @Value("${app.seed.remove-samples:false}") boolean enabled) {
        this.jdbc = jdbc;
        this.mongo = mongo;
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            log.info("Demo cleanup is off (app.seed.remove-samples=false).");
            return;
        }
        int removed = 0;
        for (String email : SAMPLE_OWNERS) {
            List<Long> owner = jdbc.queryForList("select id from staff_users where email = ?", Long.class, email);
            if (owner.isEmpty()) continue;
            Long ownerId = owner.get(0);
            for (Long libId : jdbc.queryForList("select id from libraries where owner_id = ?", Long.class, ownerId)) {
                for (String table : List.of("bookings", "seats", "coupons", "library_closures", "library_media")) {
                    try {
                        jdbc.update("delete from " + table + " where library_id = ?", libId);
                    } catch (Exception e) {
                        log.warn("Demo cleanup: skipped table {} ({})", table, e.getMessage());
                    }
                }
                mongo.remove(Query.query(Criteria.where("libraryId").is(libId)), "reviews");
                jdbc.update("delete from libraries where id = ?", libId);
                removed++;
            }
            for (String table : List.of("owner_kyc", "owner_bank")) {
                try {
                    jdbc.update("delete from " + table + " where owner_id = ?", ownerId);
                } catch (Exception e) {
                    log.warn("Demo cleanup: skipped table {} ({})", table, e.getMessage());
                }
            }
            jdbc.update("delete from staff_users where id = ?", ownerId);
            mongo.remove(Query.query(Criteria.where("recipient").is("LIBRARIAN:" + ownerId)), "notifications");
        }
        mongo.remove(Query.query(Criteria.where("consumerId").is("sample")), "reviews");
        long left = jdbc.queryForObject("select count(*) from libraries", Long.class);
        if (removed > 0) log.info("DEMO CLEANUP: removed {} demo libraries and their owners. {} real libraries remain.", removed, left);
        else log.info("DEMO CLEANUP: no demo libraries found - your database has only real data ({} libraries).", left);
    }
}
