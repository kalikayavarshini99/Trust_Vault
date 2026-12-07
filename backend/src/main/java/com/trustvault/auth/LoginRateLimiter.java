package com.trustvault.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trustvault.common.ApiException;
import com.trustvault.config.TrustVaultProperties;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sliding-window limit on failed sign-ins, per email and per client IP.
 *
 * <p>Counters are in memory. That is correct for the single-instance deployment this project
 * uses; with several instances behind a load balancer they would need a shared store.
 * THREATS.md records this limit.
 */
@Component
public class LoginRateLimiter {

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int maxPerEmail;
    private final int maxPerIp;
    private final Duration window;

    public LoginRateLimiter(TrustVaultProperties properties, Clock clock) {
        this.clock = clock;
        this.maxPerEmail = properties.security().maxLoginFailuresPerEmail();
        this.maxPerIp = properties.security().maxLoginFailuresPerIp();
        this.window = properties.security().loginFailureWindow();
    }

    public void assertAllowed(String email, String clientIp) {
        Instant now = clock.instant();
        if (count("email:" + email, now) >= maxPerEmail || count("ip:" + clientIp, now) >= maxPerIp) {
            throw ApiException.tooManyRequests("Too many failed sign-in attempts. Try again in "
                    + window.toMinutes() + " minutes.");
        }
    }

    public void recordFailure(String email, String clientIp) {
        Instant now = clock.instant();
        add("email:" + email, now);
        add("ip:" + clientIp, now);
    }

    public void recordSuccess(String email) {
        failures.remove("email:" + email);
    }

    @Scheduled(fixedDelay = 900_000)
    public void evictExpired() {
        Instant now = clock.instant();
        failures.entrySet().removeIf(entry -> {
            Deque<Instant> attempts = entry.getValue();
            synchronized (attempts) {
                prune(attempts, now);
                return attempts.isEmpty();
            }
        });
    }

    private int count(String key, Instant now) {
        Deque<Instant> attempts = failures.get(key);
        if (attempts == null) {
            return 0;
        }
        synchronized (attempts) {
            prune(attempts, now);
            return attempts.size();
        }
    }

    private void add(String key, Instant now) {
        Deque<Instant> attempts = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (attempts) {
            prune(attempts, now);
            attempts.addLast(now);
        }
    }

    private void prune(Deque<Instant> attempts, Instant now) {
        Instant cutoff = now.minus(window);
        while (!attempts.isEmpty() && attempts.peekFirst().isBefore(cutoff)) {
            attempts.pollFirst();
        }
    }
}
