package com.voidcode.picjava.security;

import com.voidcode.picjava.config.AppProperties;
import com.voidcode.picjava.util.Cidr;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Resolves the real client IP, trusting forwarded headers only from a configured proxy CIDR. */
@Component
public class ClientIp {

    private static final Logger log = LoggerFactory.getLogger(ClientIp.class);

    private final Cidr trustedProxy;

    public ClientIp(AppProperties props) {
        this.trustedProxy = parse(props.trustedProxy());
    }

    private static Cidr parse(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Cidr.parse(s);
        } catch (IllegalArgumentException e) {
            log.warn("invalid TRUSTED_PROXY, ignoring: {}", s);
            return null;
        }
    }

    public String realIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (trustedProxy != null && trustedProxy.contains(remote)) {
            // Only trust forwarded headers when the TCP peer is our known proxy.
            // CF-Connecting-IP is checked first since X-Real-IP may hold the edge IP.
            String ip = request.getHeader("CF-Connecting-IP");
            if (ip != null && !ip.isEmpty()) {
                return ip.trim();
            }
            ip = request.getHeader("X-Real-IP");
            if (ip != null && !ip.isEmpty()) {
                return ip.trim();
            }
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isEmpty()) {
                int comma = xff.indexOf(',');
                return (comma >= 0 ? xff.substring(0, comma) : xff).trim();
            }
        }
        return remote;
    }
}
