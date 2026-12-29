
package com.mivorashop;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class BootstrapAdmin {

    @Bean
    public CommandLineRunner createAdmin(
            UserRepository users,
            PasswordEncoder encoder,
            @Value("${APP_ADMIN_EMAIL:}") String email,
            @Value("${APP_ADMIN_PASSWORD:}") String password,
            @Value("${APP_ADMIN_NAME:MivoraShop Admin}") String name) {

        return args -> {

            if (email.isBlank() || password.isBlank()) {
                System.out.println("Admin bootstrap skipped. Set APP_ADMIN_EMAIL and APP_ADMIN_PASSWORD.");
                return;
            }

            String adminEmail = email.toLowerCase().trim();

            if (!users.existsByEmail(adminEmail)) {

                AppUser admin = new AppUser(
                    name,
                    adminEmail,
                    null,
                    encoder.encode(password),
                    "ADMIN"
                );

                admin.status = "ACTIVE";
                users.save(admin);

                System.out.println("MivoraShop admin account created.");
            }
        };
    }
}
