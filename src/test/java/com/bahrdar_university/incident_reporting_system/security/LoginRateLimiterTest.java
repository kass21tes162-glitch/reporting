package com.bahrdar_university.incident_reporting_system.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRateLimiterTest {

    @Test
    void blocksAfterMaxFailuresAndResetsOnSuccessOrWindowExpiry() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-06T06:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };

        LoginRateLimiter limiter = new LoginRateLimiter(3, Duration.ofMinutes(15), clock);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");

        assertThat(limiter.isBlocked(req, "student@bdu.edu.et")).isFalse();
        limiter.recordFailure(req, "student@bdu.edu.et");
        limiter.recordFailure(req, "student@bdu.edu.et");
        assertThat(limiter.isBlocked(req, "student@bdu.edu.et")).isFalse();

        limiter.recordFailure(req, "STUDENT@BDU.EDU.ET");
        assertThat(limiter.isBlocked(req, "student@bdu.edu.et")).isTrue();
        assertThat(limiter.retryAfterSeconds(req, "student@bdu.edu.et")).isGreaterThan(0);

        // Another user from same IP is still allowed until IP limit is reached
        assertThat(limiter.isBlocked(req, "other@bdu.edu.et")).isFalse();

        // Successful login clears account failure bucket
        limiter.recordSuccess(req, "student@bdu.edu.et");
        assertThat(limiter.isBlocked(req, "student@bdu.edu.et")).isFalse();

        // Advance past window to verify time expiry
        limiter.recordFailure(req, "locked@bdu.edu.et");
        limiter.recordFailure(req, "locked@bdu.edu.et");
        limiter.recordFailure(req, "locked@bdu.edu.et");
        assertThat(limiter.isBlocked(req, "locked@bdu.edu.et")).isTrue();

        now.set(now.get().plus(Duration.ofMinutes(16)));
        assertThat(limiter.isBlocked(req, "locked@bdu.edu.et")).isFalse();
    }

    @Test
    void evictsExpiredEntriesWhenCapacityThresholdIsReached() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-06T06:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };

        LoginRateLimiter limiter = new LoginRateLimiter(3, Duration.ofMinutes(15), clock, 16);
        for (int i = 0; i < 8; i++) {
            MockHttpServletRequest r = new MockHttpServletRequest();
            r.setRemoteAddr("10.0.0." + i);
            limiter.recordFailure(r, "u" + i + "@gmail.com");
        }
        assertThat(limiter.trackedKeyCount()).isEqualTo(16);

        now.set(now.get().plus(Duration.ofMinutes(20)));
        MockHttpServletRequest fresh = new MockHttpServletRequest();
        fresh.setRemoteAddr("10.0.1.1");
        limiter.recordFailure(fresh, "fresh@gmail.com");

        assertThat(limiter.trackedKeyCount()).isEqualTo(2);
    }
}
