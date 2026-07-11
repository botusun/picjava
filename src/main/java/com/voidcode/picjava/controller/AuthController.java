package com.voidcode.picjava.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import com.voidcode.picjava.config.AppProperties;
import com.voidcode.picjava.security.ClientIp;
import com.voidcode.picjava.service.AuthService;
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
        return "login";
    }

    @PostMapping("/login")
    public String loginPost(@RequestParam(defaultValue = "") String username,
                            @RequestParam(defaultValue = "") String password,
                            HttpServletRequest request, HttpServletResponse response) {
        String ip = clientIp.realIp(request);
        if (!limiter.isAllowed(ip)) {
            Flash.set(response, "error", "Too many failed attempts. Try again in 15 minutes.",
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
