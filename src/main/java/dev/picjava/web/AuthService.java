package dev.picjava.web;

import java.util.Optional;

import dev.picjava.config.AppProperties;
import dev.picjava.store.SessionRepository;
import dev.picjava.store.User;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class AuthService {

    public static final String ADMIN_USER_ID = "admin";

    public record Auth(User user, String csrfToken) {
    }

    private final SessionRepository sessions;
    private final AppProperties props;

    public AuthService(SessionRepository sessions, AppProperties props) {
        this.sessions = sessions;
        this.props = props;
    }

    public Optional<Auth> current(HttpServletRequest request) {
        return Cookies.value(request, Cookies.SESSION_COOKIE)
                .flatMap(sessions::find)
                .filter(info -> ADMIN_USER_ID.equals(info.userId()))
                .map(info -> new Auth(new User(ADMIN_USER_ID, props.adminUsername()), info.csrfToken()));
    }
}
