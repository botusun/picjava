package com.voidcode.picjava;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class PicjavaApplication {

    public static void main(String[] args) throws IOException {
        // SQLite will not create parent directories, so ensure they exist
        // before the DataSource initializes.
        String dataDir = System.getenv().getOrDefault("DATA_DIR", "data");
        if (dataDir.isBlank()) {
            dataDir = "data";
        }
        Files.createDirectories(Path.of(dataDir, "uploads"));
        SpringApplication.run(PicjavaApplication.class, args);
    }
}
