package dev.kostya.ticketplatform.order.config;

import dev.kostya.ticketplatform.order.access.AllowAllRoomAccessValidator;
import dev.kostya.ticketplatform.order.access.RoomAccessValidator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderAccessConfig {

    @Bean
    @ConditionalOnMissingBean(RoomAccessValidator.class)
    public RoomAccessValidator allowAllRoomAccessValidator() {
        return new AllowAllRoomAccessValidator();
    }
}