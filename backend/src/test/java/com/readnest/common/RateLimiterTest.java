package com.readnest.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class RateLimiterTest {

    @Test
    @DisplayName("TC-LOG-009 / TC-LOG-010 · Blocks after the limit and recovers after the window")
    void blocksAfterTheLimitAndRecoversAfterTheWindow() {
        AtomicLong now = new AtomicLong(0);
        RateLimiter r = new RateLimiter(3, 1000, now::get);
        assertTrue(r.tryAcquire("ip"));
        assertTrue(r.tryAcquire("ip"));
        assertTrue(r.tryAcquire("ip"));
        assertFalse(r.tryAcquire("ip"));
        assertTrue(r.tryAcquire("other-ip"), "keys are separate");
        now.set(1000);
        assertTrue(r.tryAcquire("ip"), "window passed");
    }
}
