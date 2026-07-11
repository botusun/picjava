package com.voidcode.picjava;

import com.voidcode.picjava.security.LoginRateLimiter;
import com.voidcode.picjava.store.SessionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MaintenanceTasks {

    private final SessionRepository sessions;
    private final LoginRateLimiter limiter;

    public MaintenanceTasks(SessionRepository sessions, LoginRateLimiter limiter) {
        this.sessions = sessions;
        this.limiter = limiter;
    }

    @Scheduled(fixedRate = 10 * 60 * 1000)
    public void cleanup() {
        sessions.deleteExpired();
        limiter.cleanup();
    }
}
