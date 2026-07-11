package com.voidcode.picjava.config;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "picjava")
public record AppProperties(
        String dataDir,
        String adminUsername,
        String adminPassword,
        boolean secureCookies,
        String trustedProxy) {

    public Path uploadDir() {
        return Path.of(dataDir, "uploads");
    }
}
