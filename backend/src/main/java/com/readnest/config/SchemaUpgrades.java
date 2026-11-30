package com.readnest.config;

import com.readnest.booking.Booking;
import com.readnest.booking.BookingRules;
import com.readnest.booking.BookingStatus;
import com.readnest.booking.SeatHold;
import com.readnest.booking.SeatHoldRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Small one-time upgrades for databases created by older versions of ReadNest. Safe to run every start.
 *  - bookings.version: older rows get 0 (needed by optimistic locking)
 *  - seat_holds: active bookings made before the database rule existed get their holds
 *  - unique indexes for seat holds, closures and coupons (database-level duplicate protection)
 */
@Component
@Order(-10)
public class SchemaUpgrades implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaUpgrades.class);

    private final JdbcTemplate jdbc;
    private final SeatHoldRepository holds;
    private final com.readnest.booking.BookingRepository bookings;

    public SchemaUpgrades(JdbcTemplate jdbc, SeatHoldRepository holds, com.readnest.booking.BookingRepository bookings) {
        this.jdbc = jdbc;
        this.holds = holds;
        this.bookings = bookings;
    }

    @Override
    public void run(String... args) {
        // SQLite cannot add UNIQUE constraints to an existing table, so Hibernate's @UniqueConstraint is not
        // always created. These indexes give the same database-level guarantee on new and old databases.
        uniqueIndex("ux_seat_holds_seat_day_part", "seat_holds", "seat_id, date, part");
        uniqueIndex("ux_closures_library_date", "library_closures", "library_id, date");
        uniqueIndex("ux_coupons_library_code", "coupons", "library_id, code");
        // lookups that grow with the number of bookings (PostgreSQL gets the same from its Flyway migration)
        index("ix_bookings_consumer", "bookings", "consumer_id, created_at");
        index("ix_bookings_library_dates", "bookings", "library_id, date, end_date");
        index("ix_seat_holds_booking", "seat_holds", "booking_id");
        index("ix_seats_library", "seats", "library_id");

        // PAN numbers saved before encryption existed: encrypt them now (KYC_ENCRYPTION_KEY)
        int enc = 0;
        for (java.util.Map<String, Object> row : jdbc.queryForList(
                "select id, pan_number from owner_kyc where pan_number is not null and pan_number <> '' and pan_number not like 'enc:v1:%'")) {
            enc += jdbc.update("update owner_kyc set pan_number = ? where id = ?",
                    com.readnest.crypto.FieldCrypto.encrypt(String.valueOf(row.get("pan_number"))), ((Number) row.get("id")).longValue());
        }
        if (enc > 0) log.info("Upgrade: encrypted {} stored PAN numbers", enc);

        int v = jdbc.update("update bookings set version = 0 where version is null");
        if (v > 0) log.info("Upgrade: {} bookings ready for optimistic locking", v);

        // only the bookings that need it (not findAll: with several servers and many bookings every start would read them all)
        String today = LocalDate.now().toString();
        int added = 0, clashes = 0;
        for (Booking b : bookings.findActiveWithoutHolds(List.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN), today)) {
            for (String[] h : BookingRules.holds(LocalDate.parse(b.getDate()), b.getDays(), b.getSlot())) {
                try {
                    holds.saveAndFlush(new SeatHold(b.getSeatId(), h[0], h[1], b.getId()));
                    added++;
                } catch (Exception e) {
                    clashes++;     // an old double booking: keep both bookings, but log it for the owner
                    log.warn("Upgrade: booking {} overlaps another booking on seat {} ({} {})", b.getCode(), b.getSeatLabel(), h[0], h[1]);
                }
            }
        }
        if (added > 0) log.info("Upgrade: added {} seat holds for existing bookings{}", added, clashes > 0 ? " (" + clashes + " old clashes logged)" : "");
    }

    private void index(String name, String table, String columns) {
        try {
            jdbc.execute("CREATE INDEX IF NOT EXISTS " + name + " ON " + table + " (" + columns + ")");
        } catch (Exception e) {
            log.warn("Upgrade: could not add index {} on {}: {}", name, table, e.getMessage());
        }
    }

    private void uniqueIndex(String name, String table, String columns) {
        try {
            jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS " + name + " ON " + table + " (" + columns + ")");
        } catch (Exception e) {
            log.warn("Upgrade: could not add unique index {} on {} ({}). Old duplicate rows? {}", name, table, columns, e.getMessage());
        }
    }
}
