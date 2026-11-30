package com.readnest.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Repeating jobs with several servers. (The PostgreSQL lock itself runs in the cloud check.) */
@DisplayName("Jobs on several servers (SCL)")
class JobLockTest {

    @Test
    @DisplayName("TC-SCL-024 · On SQLite (one server) a job simply runs; JOBS_ENABLED=false switches jobs off")
    void sqliteAndSwitch() {
        AtomicInteger runs = new AtomicInteger();
        JobLock on = new JobLock(null, null, new SqlVendor("jdbc:sqlite:x.db"), true);
        assertTrue(on.runExclusive("job", runs::incrementAndGet));
        JobLock off = new JobLock(null, null, new SqlVendor("jdbc:sqlite:x.db"), false);
        assertFalse(off.runExclusive("job", runs::incrementAndGet));
        assertEquals(1, runs.get());
    }

    @Test
    @DisplayName("TC-SCL-025 · Every server computes the same lock number for a job; different jobs differ")
    void lockIds() {
        assertEquals(JobLock.lockId("expire-unpaid-online-bookings"), JobLock.lockId("expire-unpaid-online-bookings"));
        assertNotEquals(JobLock.lockId("expire-unpaid-online-bookings"), JobLock.lockId("clean-idempotency-keys"));
    }
}
