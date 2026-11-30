package com.readnest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Makes a scheduled job run on ONE server at a time when several copies of the backend run behind a load balancer.
 *   PostgreSQL: a transaction-level advisory lock (pg_try_advisory_xact_lock); the other servers skip that round.
 *   SQLite: there is only one server, so the job just runs.
 * JOBS_ENABLED=false switches the jobs off on a server completely (for example on extra web-only servers).
 */
@Component
public class JobLock {

    private static final Logger log = LoggerFactory.getLogger(JobLock.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final SqlVendor vendor;
    private final boolean enabled;

    public JobLock(JdbcTemplate jdbc, TransactionTemplate tx, SqlVendor vendor, @Value("${app.jobs.enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.vendor = vendor;
        this.enabled = enabled;
    }

    /** Runs the job unless another server is running it right now. Returns true if it ran here. */
    public boolean runExclusive(String name, Runnable job) {
        if (!enabled) return false;
        if (!vendor.postgres()) {
            job.run();
            return true;
        }
        Boolean ran = tx.execute(status -> {
            Boolean got = jdbc.queryForObject("select pg_try_advisory_xact_lock(?)", Boolean.class, lockId(name));
            if (!Boolean.TRUE.equals(got)) {
                log.debug("Job {} is running on another server; skipped here", name);
                return false;
            }
            job.run();     // runs inside this transaction, so the lock is held until the job's work is committed
            return true;
        });
        return Boolean.TRUE.equals(ran);
    }

    /** Stable 64-bit number for a job name (the same on every server). */
    static long lockId(String name) {
        long h = 1125899906842597L;
        for (int i = 0; i < name.length(); i++) h = 31 * h + name.charAt(i);
        return h;
    }
}
