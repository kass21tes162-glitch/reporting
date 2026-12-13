package com.bahrdar_university.incident_reporting_system.security;

import jakarta.servlet.http.HttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding-window rate limiter for failed login attempts.
 * Tracks attempts per (IP + email) and per IP to slow down brute-force and credential-stuffing attacks.
 */
public class LoginRateLimiter {

    private static final int DEFAULT_MAX_TRACKED_KEYS = 10_000;

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    private final int maxTrackedKeys;
    private final ConcurrentHashMap<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

    public LoginRateLimiter(int maxAttempts, Duration window) {
        this(maxAttempts, window, Clock.systemUTC(), DEFAULT_MAX_TRACKED_KEYS);
    }

    public LoginRateLimiter(int maxAttempts, Duration window, Clock clock) {
        this(maxAttempts, window, clock, DEFAULT_MAX_TRACKED_KEYS);
    }

    public LoginRateLimiter(int maxAttempts, Duration window, Clock clock, int maxTrackedKeys) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.window = window.isNegative() || window.isZero() ? Duration.ofMinutes(15) : window;
        this.clock = clock;
        this.maxTrackedKeys = Math.max(16, maxTrackedKeys);
    }

    public int trackedKeyCount() {
        return attempts.size();
    }

    public boolean isBlocked(HttpServletRequest request, String email) {
        return retryAfterSeconds(request, email) > 0;
    }

    public long retryAfterSeconds(HttpServletRequest request, String email) {
        String ip = clientIp(request);
        String key = accountKey(ip, email);
        long accountWait = retryAfterForKey(key, maxAttempts);
        long ipWait = retryAfterForKey("ip:" + ip, Math.max(maxAttempts * 3, 15));
        return Math.max(accountWait, ipWait);
    }

    public void recordFailure(HttpServletRequest request, String email) {
        Instant now = clock.instant();
        String ip = clientIp(request);
        addAttempt(accountKey(ip, email), now);
        addAttempt("ip:" + ip, now);
    }

    public void recordSuccess(HttpServletRequest request, String email) {
        String ip = clientIp(request);
        attempts.remove(accountKey(ip, email));
    }

    private long retryAfterForKey(String key, int limit) {
        Deque<Instant> queue = attempts.get(key);
        if (queue == null) {
            return 0;
        }
        Instant now = clock.instant();
        synchronized (queue) {
            prune(queue, now);
            if (queue.size() < limit) {
                if (queue.isEmpty()) {
                    attempts.remove(key, queue);
                }
                return 0;
            }
            Instant oldest = queue.peekFirst();
            if (oldest == null) {
                return 0;
            }
            long seconds = Duration.between(now, oldest.plus(window)).getSeconds();
            return Math.max(1, seconds);
        }
    }

    private void addAttempt(String key, Instant now) {
        if (attempts.size() >= maxTrackedKeys && !attempts.containsKey(key)) {
            evictExpiredEntries(now);
        }
        Deque<Instant> queue = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (queue) {
            prune(queue, now);
            queue.addLast(now);
        }
    }

    private void evictExpiredEntries(Instant now) {
        attempts.forEach((k, queue) -> {
            synchronized (queue) {
                prune(queue, now);
                if (queue.isEmpty()) {
                    attempts.remove(k, queue);
                }
            }
        });
        if (attempts.size() >= maxTrackedKeys) {
            int excess = attempts.size() - maxTrackedKeys + 1;
            var it = attempts.keySet().iterator();
            while (it.hasNext() && excess > 0) {
                it.next();
                it.remove();
                excess--;
            }
        }
    }

    private void prune(Deque<Instant> queue, Instant now) {
        Instant cutoff = now.minus(window);
        while (!queue.isEmpty() && !queue.peekFirst().isAfter(cutoff)) {
            queue.pollFirst();
        }
    }

    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String addr = request.getRemoteAddr();
        return addr == null || addr.isBlank() ? "unknown" : addr;
    }

    private static String accountKey(String ip, String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return "acct:" + ip + "|" + normalized;
    }
}
