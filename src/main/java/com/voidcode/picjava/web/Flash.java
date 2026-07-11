package com.voidcode.picjava.web;

import java.time.Duration;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** One-shot flash messages carried in a short-lived cookie as "type|message". */
public final class Flash {

    public record Message(String type, String message) {
    }

    private Flash() {
    }

    public static void set(HttpServletResponse response, String type, String message, boolean secure) {
        String clean = message.replace('\r', ' ').replace('\n', ' ');
        Cookies.set(response, Cookies.FLASH_COOKIE, type + "|" + clean, Duration.ofSeconds(60), secure);
    }

    public static Optional<Message> from(HttpServletRequest request) {
        return Cookies.value(request, Cookies.FLASH_COOKIE).flatMap(val -> {
            int idx = val.indexOf('|');
            if (idx < 0) {
                return Optional.empty();
            }
            return Optional.of(new Message(val.substring(0, idx), val.substring(idx + 1)));
        });
    }
}
