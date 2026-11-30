package com.readnest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

import java.io.File;

/**
 * Entry point. Run this class (or `mvn spring-boot:run`) to start the API on http://localhost:8080
 *
 * We exclude UserDetailsServiceAutoConfiguration because we do our own login with JWT tokens,
 * so Spring should not create its default "user" with a random password.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@org.springframework.scheduling.annotation.EnableScheduling   // runs PaymentService's clean-up every 5 minutes
public class ReadNestApplication {

    public static void main(String[] args) {
        // SQLite cannot create missing folders, so make sure the data folder exists first
        // (./data on a laptop, DATA_DIR on a server, e.g. /var/data/db on Render's disk)
        String dataDir = System.getenv().getOrDefault("DATA_DIR", "data");
        new File(dataDir).mkdirs();
        SpringApplication.run(ReadNestApplication.class, args);
    }
}
