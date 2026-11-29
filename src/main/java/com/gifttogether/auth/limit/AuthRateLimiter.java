package com.gifttogether.auth.limit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.LongSupplier;

@Component
public class AuthRateLimiter {
    enum Scope {
        LOGIN_SOURCE(1, 2500), LOGIN_ACCOUNT(5, 5000), SIGNUP_SOURCE(10, 2500);

        final long window;
        final int keys;

        Scope(int minutes, int keys) {
            this.window = Duration.ofMinutes(minutes).toNanos();
            this.keys = keys;
        }
    }

    private static final long IDLE = Duration.ofMinutes(15).toNanos();
    private static final long SECOND = Duration.ofSeconds(1).toNanos();
    private final Map<Scope, Map<String, ArrayDeque<Long>>> buckets = new EnumMap<>(Scope.class);
    private final Map<Scope, Integer> limits;
    private final LongSupplier nanos;

    @Autowired
    public AuthRateLimiter(@Value("${auth.rate-limit.login-source:30}") int loginSource,
                           @Value("${auth.rate-limit.login-account:5}") int loginAccount,
                           @Value("${auth.rate-limit.signup-source:10}") int signupSource) {
        this(loginSource, loginAccount, signupSource, System::nanoTime);
    }

    AuthRateLimiter(int loginSource, int loginAccount, int signupSource, LongSupplier nanos) {
        limits = Map.of(Scope.LOGIN_SOURCE, loginSource, Scope.LOGIN_ACCOUNT, loginAccount,
                Scope.SIGNUP_SOURCE, signupSource);
        if (limits.values().stream().anyMatch(limit -> limit < 1 || limit > 100)) {
            throw new IllegalArgumentException("Auth rate limits must be between 1 and 100");
        }
        this.nanos = nanos;
        for (Scope scope : Scope.values()) {
            buckets.put(scope, new LinkedHashMap<>());
        }
    }

    void checkSource(boolean login, String source) {
        consume(login ? Scope.LOGIN_SOURCE : Scope.SIGNUP_SOURCE, source);
    }

    public void checkLoginAccount(String source, String email) {
        // The source is a canonical address. The digest is fixed-length and contains no delimiter.
        consume(Scope.LOGIN_ACCOUNT, source + "|" + digest(email));
    }

    synchronized void consume(Scope scope, String key) {
        long now = nanos.getAsLong();
        var entries = buckets.get(scope);
        var attempts = entries.get(key);
        if (attempts == null || idle(attempts, now)) {
            if (entries.size() >= scope.keys) {
                purge(entries, now);
                if (entries.size() >= scope.keys) {
                    throw new RateLimited(60);
                }
            }
            attempts = new ArrayDeque<>();
            entries.put(key, attempts);
        }
        while (!attempts.isEmpty() && now - attempts.getFirst() >= scope.window) {
            attempts.removeFirst();
        }
        if (attempts.size() >= limits.get(scope)) {
            long remaining = scope.window - (now - attempts.getFirst());
            throw new RateLimited((remaining + SECOND - 1) / SECOND);
        }
        attempts.addLast(now);
        // Keep accepted requests in idle-expiration order; rejects never extend an entry's life.
        entries.remove(key);
        entries.put(key, attempts);
    }

    @Scheduled(fixedDelay = 30_000)
    synchronized void cleanup() {
        long now = nanos.getAsLong();
        buckets.values().forEach(entries -> purge(entries, now));
    }

    private static void purge(Map<String, ArrayDeque<Long>> entries, long now) {
        var oldest = entries.values().iterator();
        while (oldest.hasNext() && idle(oldest.next(), now)) {
            oldest.remove();
        }
    }

    private static boolean idle(ArrayDeque<Long> attempts, long now) {
        return now - attempts.getLast() >= IDLE;
    }

    private static String digest(String email) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(email.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static final class RateLimited extends RuntimeException {
        private final long retryAfter;

        RateLimited(long retryAfter) {
            this.retryAfter = retryAfter;
        }

        public long retryAfter() {
            return retryAfter;
        }
    }
}
