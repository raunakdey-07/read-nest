package com.readnest.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.File;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Copies of the SQLite database on a real server. Uses a small SQLite file of its own. */
@DisplayName("Database backups (BAK)")
class DatabaseBackupTest {

    @TempDir
    Path dir;

    private JdbcTemplate sqlite(File file) {
        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:sqlite:" + file.getPath().replace('\\', '/'));
        ds.setDriverClassName("org.sqlite.JDBC");
        return new JdbcTemplate(ds);
    }

    private int count(JdbcTemplate jdbc, String sql) {
        Integer n = jdbc.queryForObject(sql, Integer.class);
        return n == null ? 0 : n;
    }

    @Test
    @DisplayName("TC-BAK-001 · A backup is a complete copy of the database")
    void fullCopy() {
        JdbcTemplate db = sqlite(dir.resolve("live.db").toFile());
        db.execute("create table bookings (id integer primary key, code text)");
        db.update("insert into bookings (code) values ('RN1'), ('RN2'), ('RN3')");
        DatabaseBackup backup = new DatabaseBackup(db, true, "jdbc:sqlite:test.db", dir.resolve("backups").toString(), 14);
        File copy = backup.backupNow("test");
        assertNotNull(copy, "backup made");
        assertTrue(copy.length() > 0);
        assertEquals(3, count(sqlite(copy), "select count(*) from bookings"));
    }

    @Test
    @DisplayName("TC-BAK-002 · Only the newest copies are kept")
    void keepsNewest() throws Exception {
        JdbcTemplate db = sqlite(dir.resolve("live2.db").toFile());
        db.execute("create table t (id integer)");
        File backups = dir.resolve("b2").toFile();
        DatabaseBackup backup = new DatabaseBackup(db, true, "jdbc:sqlite:test.db", backups.getPath(), 2);
        for (int i = 0; i < 4; i++) {
            assertNotNull(backup.backupNow("n" + i));
            Thread.sleep(1100);   // file names carry the time to the second
        }
        File[] left = backups.listFiles((d, n) -> n.endsWith(".db"));
        assertNotNull(left);
        assertEquals(2, left.length);
    }

    @Test
    @DisplayName("TC-BAK-003 · A failed backup does not stop the server")
    void failureIsSafe() {
        JdbcTemplate db = sqlite(dir.resolve("live3.db").toFile());
        File blocker = dir.resolve("not-a-folder").toFile();
        assertTrue(blocker.mkdirs() || blocker.exists());
        File asFile = new File(blocker, "file.txt");
        try { assertTrue(asFile.createNewFile()); } catch (Exception e) { throw new RuntimeException(e); }
        DatabaseBackup backup = new DatabaseBackup(db, true, "jdbc:sqlite:test.db", asFile.getPath(), 3);   // a file where a folder should be
        assertEquals(null, backup.backupNow("x"));
    }
}
