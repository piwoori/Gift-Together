package com.gifttogether.auth.limit;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static com.gifttogether.auth.limit.AuthRateLimiter.Scope.*;
import static org.junit.jupiter.api.Assertions.*;

class AuthRateLimiterTest {
    private final AtomicLong now = new AtomicLong();
    private final AuthRateLimiter limiter = new AuthRateLimiter(30, 5, 10, now::get);

    @Test
    void independentWindowsAndRetryAfter() {
        for (int i = 0; i < 30; i++) limiter.checkSource(true, "192.0.2.1");
        for (int i = 0; i < 10; i++) limiter.checkSource(false, "192.0.2.1");
        for (int i = 0; i < 5; i++) limiter.checkLoginAccount("192.0.2.1", "user@example.test");
        assertEquals(60, retry(LOGIN_SOURCE, "192.0.2.1"));
        assertEquals(600, retry(SIGNUP_SOURCE, "192.0.2.1"));
        assertEquals(300, assertThrows(AuthRateLimiter.RateLimited.class,
                () -> limiter.checkLoginAccount("192.0.2.1", "user@example.test")).retryAfter());
        limiter.checkLoginAccount("192.0.2.1", "other@example.test");
        limiter.checkLoginAccount("192.0.2.2", "user@example.test");
        limiter.checkSource(true, "192.0.2.2");
        now.set(Duration.ofMinutes(1).toNanos() - 1);
        assertEquals(1, retry(LOGIN_SOURCE, "192.0.2.1"));
        now.incrementAndGet();
        limiter.checkSource(true, "192.0.2.1");
        now.incrementAndGet();
        limiter.checkSource(true, "192.0.2.1");
    }

    @Test
    void capsParallelAdmissionsAndKeepsExistingKeysAtCapacity() {
        AtomicInteger allowed = new AtomicInteger();
        IntStream.range(0, 100).parallel().forEach(i -> {
            try {
                limiter.consume(LOGIN_SOURCE, "same");
                allowed.incrementAndGet();
            } catch (AuthRateLimiter.RateLimited ignored) {
                // The parallel callers compete for 30 slots.
            }
        });
        assertEquals(30, allowed.get());
        for (var scope : AuthRateLimiter.Scope.values()) {
            int used = scope == LOGIN_SOURCE ? 1 : 0;
            for (int i = used; i < scope.keys; i++) limiter.consume(scope, "key" + i);
            assertEquals(60, retry(scope, "overflow"));
        }
        assertEquals(60, retry(LOGIN_SOURCE, "same"));
        limiter.consume(SIGNUP_SOURCE, "key0");
        now.set(Duration.ofMinutes(15).toNanos());
        IntStream.range(0, 100).parallel().forEach(i -> {
            limiter.cleanup();
            limiter.consume(LOGIN_SOURCE, "new" + i);
        });
        for (var scope : AuthRateLimiter.Scope.values()) limiter.consume(scope, "overflow");
    }

    @Test
    void rejectsUnboundedConfiguredLimits() {
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(101, 5, 10, now::get));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(30, 0, 10, now::get));
    }

    private long retry(AuthRateLimiter.Scope scope, String key) {
        return assertThrows(AuthRateLimiter.RateLimited.class, () -> limiter.consume(scope, key)).retryAfter();
    }
}
