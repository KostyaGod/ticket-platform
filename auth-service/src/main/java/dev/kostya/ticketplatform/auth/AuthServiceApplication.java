package dev.kostya.ticketplatform.auth;

import dev.kostya.ticketplatform.auth.config.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@EnableConfigurationProperties(JwtProperties.class)
@SpringBootApplication(scanBasePackages = {
        "dev.kostya.ticketplatform.auth",
        "dev.kostya.ticketplatform.common"
})
public class AuthServiceApplication {
    static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}