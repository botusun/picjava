package com.voidcode.picjava.service;

import java.util.Optional;

import com.voidcode.picjava.config.AppProperties;
import com.voidcode.picjava.web.Cookies;
import com.voidcode.picjava.store.SessionRepository;
import com.voidcode.picjava.store.User;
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
