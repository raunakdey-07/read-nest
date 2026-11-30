package com.readnest.config;

import com.readnest.payment.PaymentService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * All repeating jobs in one place. Each runs through JobLock, so with several backend servers
 * only one of them does the work each round.
 */
@Component
public class ScheduledJobs {

    private final JobLock lock;
    private final PaymentService payments;
    private final com.readnest.idempotency.IdempotencyService idempotency;

    private final com.readnest.auth.RefreshTokenService refreshTokens;

    public ScheduledJobs(JobLock lock, PaymentService payments, com.readnest.idempotency.IdempotencyService idempotency,
                         com.readnest.auth.RefreshTokenService refreshTokens) {
        this.lock = lock;
        this.payments = payments;
        this.idempotency = idempotency;
        this.refreshTokens = refreshTokens;
    }

    /** Every 5 minutes: online bookings not paid within 20 minutes free their seat. */
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void expireUnpaidOnlineBookings() {
        lock.runExclusive("expire-unpaid-online-bookings", payments::expireUnpaidOnlineBookings);
    }

    /** Every hour: forget idempotency keys older than 24 hours and long-expired refresh tokens. */
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 120_000)
    public void cleanIdempotencyKeys() {
        lock.runExclusive("clean-idempotency-keys", idempotency::deleteOld);
        lock.runExclusive("clean-refresh-tokens", refreshTokens::deleteExpired);
    }
}
