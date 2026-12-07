package dev.kostya.ticketplatform.order.websocket;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
public class RedisExpirationListenerConfig {
    private static final String EXPIRED_EVENTS_PATTERN = "__keyevent@*__:expired";

    @Bean
    public RedisMessageListenerContainer redisExpirationListenerContainer(
            RedisConnectionFactory connectionFactory,
            SeatHoldExpirationListener seatHoldExpirationListener
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(
                seatHoldExpirationListener,
                new PatternTopic(EXPIRED_EVENTS_PATTERN)
        );

        return container;
    }
}
