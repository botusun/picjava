package com.voidcode.picjava.security;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

/** Per-IP brute-force protection: 5 failed attempts lock login for 15 minutes. */
@Component
public class LoginRateLimiter {

    static final int MAX_ATTEMPTS = 5;
    static final Duration LOCKOUT = Duration.ofMinutes(15);

    private static final class Attempts {
        int count;
        Instant lastSeen;
    }

    private final Map<String, Attempts> attempts = new HashMap<>();

    public synchronized boolean isAllowed(String ip) {
        Attempts a = attempts.get(ip);
        if (a == null) {
            return true;
        }
        if (isExpired(a)) {
            attempts.remove(ip);
            return true;
        }
        return a.count < MAX_ATTEMPTS;
    }

    public synchronized void recordFailure(String ip) {
        Attempts a = attempts.get(ip);
        if (a == null || isExpired(a)) {
            a = new Attempts();
            a.lastSeen = Instant.now();
            attempts.put(ip, a);
        }
        a.count++;
    }

    public synchronized void recordSuccess(String ip) {
        attempts.remove(ip);
    }

    public synchronized void cleanup() {
        attempts.values().removeIf(this::isExpired);
    }

    private boolean isExpired(Attempts a) {
        return Duration.between(a.lastSeen, Instant.now()).compareTo(LOCKOUT) >= 0;
    }
}
