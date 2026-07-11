package com.voidcode.picjava.store;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import com.voidcode.picjava.util.Ids;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SessionRepository {

    public static final Duration SESSION_DURATION = Duration.ofDays(7);

    public record NewSession(String token, String csrfToken) {
    }

    private final JdbcTemplate jdbc;

    public SessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public NewSession create(String userId) {
        String token = Ids.newId() + Ids.newId();
        String csrfToken = Ids.newId();
        long expiresAt = Instant.now().plus(SESSION_DURATION).getEpochSecond();
        jdbc.update(
                "INSERT INTO sessions (token, user_id, csrf_token, expires_at) VALUES (?, ?, ?, ?)",
                token, userId, csrfToken, expiresAt);
        return new NewSession(token, csrfToken);
    }

    public Optional<SessionInfo> find(String token) {
        return jdbc.query(
                "SELECT user_id, csrf_token FROM sessions WHERE token = ? AND expires_at > ?",
                (rs, rowNum) -> new SessionInfo(rs.getString("user_id"), rs.getString("csrf_token")),
                token, Instant.now().getEpochSecond()
        ).stream().findFirst();
    }

    public void delete(String token) {
        jdbc.update("DELETE FROM sessions WHERE token = ?", token);
    }

    public void deleteExpired() {
        jdbc.update("DELETE FROM sessions WHERE expires_at <= ?", Instant.now().getEpochSecond());
    }
}
