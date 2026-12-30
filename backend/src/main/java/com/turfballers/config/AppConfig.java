package com.turfballers.config;

import com.turfballers.entity.AdminUser;
import com.turfballers.repository.AdminUserRepository;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Locale;

@Configuration
public class AppConfig {

    /** "Today" and "now" follow the turf's time zone, not the server's. */
    @Bean
    Clock clock(@Value("${app.timezone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /** Creates the first admin from ADMIN_EMAIL / ADMIN_PASSWORD. Does nothing once one exists. */
    @Bean
    ApplicationRunner initialAdmin(AdminUserRepository admins, PasswordEncoder encoder,
                                   @Value("${app.admin.email}") String email,
                                   @Value("${app.admin.password}") String password,
                                   @Value("${app.admin.name}") String name) {
        return args -> {
            var log = LoggerFactory.getLogger(AppConfig.class);
            if (admins.count() > 0) return;
            if (email.isBlank() || password.isBlank()) {
                log.warn("No admin account exists. Set ADMIN_EMAIL and ADMIN_PASSWORD, then restart.");
                return;
            }
            if (password.length() < 12) {
                throw new IllegalStateException("ADMIN_PASSWORD must be at least 12 characters");
            }
            AdminUser admin = new AdminUser();
            admin.email = email.trim().toLowerCase(Locale.ROOT);
            admin.passwordHash = encoder.encode(password);
            admin.fullName = name;
            admins.save(admin);
            log.info("Initial admin account created.");
        };
    }
}
