package com.readnest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Copies of the SQLite database (owners, libraries, seats, bookings, payments), made while the app runs:
 *   - once every time the server starts (before anything else changes the data)
 *   - every night at 03:00 India time
 * Each copy is a complete .db file in BACKUP_DIR; the newest app.backup.keep copies are kept.
 * Uses SQLite's "VACUUM INTO", which makes a consistent copy even while people are booking.
 * Switched on with BACKUP_ENABLED=true (on by default on the server, off on a laptop and in tests).
 */
@Component
@Order(-20)   // before SchemaUpgrades (-10), the demo clean-up (0) and DataSeeder change anything
public class DatabaseBackup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseBackup.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final File dir;
    private final int keep;

    public DatabaseBackup(JdbcTemplate jdbc,
                          @Value("${app.backup.enabled:false}") boolean enabled,
                          @Value("${spring.datasource.url:}") String datasourceUrl,
                          @Value("${app.backup.dir:./data/backups}") String dir,
                          @Value("${app.backup.keep:14}") int keep) {
        this.jdbc = jdbc;
        // VACUUM INTO is SQLite only; a PostgreSQL server is backed up by its provider
        this.enabled = enabled && !PostgresSupport.isPostgres(datasourceUrl);
        this.dir = new File(dir);
        this.keep = Math.max(1, keep);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (enabled) backupNow("start");
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Kolkata")
    public void nightly() {
        if (enabled) backupNow("nightly");
    }

    /** Makes one copy now and removes the oldest ones. Returns the new file, or null if it failed. */
    public synchronized File backupNow(String label) {
        try {
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("cannot create " + dir);
            File target = new File(dir, "readnest-" + LocalDateTime.now().format(STAMP) + "-" + label + ".db");
            jdbc.execute("VACUUM INTO '" + target.getPath().replace("'", "''") + "'");
            log.info("Database backup saved: {} ({} KB)", target.getPath(), target.length() / 1024);
            prune();
            return target;
        } catch (Exception e) {
            log.error("Database backup FAILED: {}", e.getMessage());
            return null;
        }
    }

    private void prune() {
        File[] all = dir.listFiles((d, n) -> n.startsWith("readnest-") && n.endsWith(".db"));
        if (all == null || all.length <= keep) return;
        Arrays.sort(all, Comparator.comparing(File::getName));   // names start with the date, so oldest first
        for (int i = 0; i < all.length - keep; i++) {
            if (!all[i].delete()) log.warn("Could not delete old backup {}", all[i]);
        }
    }
}
