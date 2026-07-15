package com.voidcode.picjava.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

import com.voidcode.picjava.config.AppProperties;
import com.voidcode.picjava.security.ClientIp;
import com.voidcode.picjava.service.AuthService;
import com.voidcode.picjava.util.Ids;
import com.voidcode.picjava.web.Cookies;
import com.voidcode.picjava.web.Flash;
import com.voidcode.picjava.security.LoginRateLimiter;
import com.voidcode.picjava.store.SessionRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class AuthController {

    private final AppProperties props;
    private final SessionRepository sessions;
    private final AuthService auth;
    private final LoginRateLimiter limiter;
    private final ClientIp clientIp;

    public AuthController(AppProperties props, SessionRepository sessions, AuthService auth,
                          LoginRateLimiter limiter, ClientIp clientIp) {
        this.props = props;
        this.sessions = sessions;
        this.auth = auth;
        this.limiter = limiter;
        this.clientIp = clientIp;
    }

    @GetMapping("/")
    public String index(HttpServletRequest request) {
        return auth.current(request).isPresent() ? "redirect:/dashboard" : "redirect:/login";
    }

    /** How long the pre-login CSRF cookie (double-submit pattern) stays valid. */
    private static final Duration LOGIN_CSRF_DURATION = Duration.ofHours(4);

    @GetMapping("/login")
    public String loginPage(HttpServletRequest request, HttpServletResponse response, Model model) {
        if (auth.current(request).isPresent()) {
            return "redirect:/dashboard";
        }
        Flash.from(request).ifPresent(f -> {
            model.addAttribute("flash", f.message());
            model.addAttribute("flashType", f.type());
        });
        Cookies.expire(response, Cookies.FLASH_COOKIE, props.secureCookies());

        // Reuse the existing token so the form still works with multiple login tabs open.
        String loginCsrf = Cookies.value(request, Cookies.LOGIN_CSRF_COOKIE)
                .filter(v -> !v.isBlank())
                .orElseGet(Ids::newId);
        Cookies.set(response, Cookies.LOGIN_CSRF_COOKIE, loginCsrf, LOGIN_CSRF_DURATION,
                props.secureCookies());
        model.addAttribute("loginCsrf", loginCsrf);
        return "login";
    }

    @PostMapping("/login")
    public String loginPost(@RequestParam(defaultValue = "") String username,
                            @RequestParam(defaultValue = "") String password,
                            @RequestParam(name = "_csrf", defaultValue = "") String csrf,
                            HttpServletRequest request, HttpServletResponse response) {
        String ip = clientIp.realIp(request);
        if (!limiter.isAllowed(ip)) {
            Flash.set(response, "error", "Too many failed attempts. Try again in 15 minutes.",
                    props.secureCookies());
            return "redirect:/login";
        }

        // Double-submit check: the form token must match the cookie set by GET /login.
        String cookieCsrf = Cookies.value(request, Cookies.LOGIN_CSRF_COOKIE).orElse("");
        if (cookieCsrf.isBlank() || !MessageDigest.isEqual(
                csrf.getBytes(StandardCharsets.UTF_8),
                cookieCsrf.getBytes(StandardCharsets.UTF_8))) {
            Flash.set(response, "error", "The form expired — please try again.",
                    props.secureCookies());
            return "redirect:/login";
        }

        boolean usernameOk = MessageDigest.isEqual(
                username.trim().getBytes(StandardCharsets.UTF_8),
                props.adminUsername().getBytes(StandardCharsets.UTF_8));
        boolean passwordOk = MessageDigest.isEqual(
                password.getBytes(StandardCharsets.UTF_8),
                props.adminPassword().getBytes(StandardCharsets.UTF_8));
        if (usernameOk & passwordOk) {
            limiter.recordSuccess(ip);
            SessionRepository.NewSession session = sessions.create(AuthService.ADMIN_USER_ID);
            Cookies.set(response, Cookies.SESSION_COOKIE, session.token(),
                    SessionRepository.SESSION_DURATION, props.secureCookies());
            Cookies.expire(response, Cookies.LOGIN_CSRF_COOKIE, props.secureCookies());
            return "redirect:/dashboard";
        }

        limiter.recordFailure(ip);
        Flash.set(response, "error", "Invalid username or password", props.secureCookies());
        return "redirect:/login";
    }

    @PostMapping("/logout")
    public String logout(@RequestParam(name = "_csrf", defaultValue = "") String csrf,
                         HttpServletRequest request, HttpServletResponse response) {
        auth.current(request).ifPresent(a -> {
            if (!a.csrfToken().equals(csrf)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "invalid CSRF token");
            }
        });
        Cookies.value(request, Cookies.SESSION_COOKIE).ifPresent(sessions::delete);
        Cookies.expire(response, Cookies.SESSION_COOKIE, props.secureCookies());
        return "redirect:/login";
    }
}
