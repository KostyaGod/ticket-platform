package dev.kostya.ticketplatform.order.websocket;

import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.services.QueueTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class LocalWsQueueTokenVerifier implements WsQueueTokenVerifier {
    private final WaitingRoomProperties waitingRoomProperties;
    private final QueueTokenService queueTokenService;

    @Override
    public boolean isWaitingRoomEnabled() {
        return waitingRoomProperties.isEnabled();
    }

    @Override
    public boolean isValidToken(String token, Long userId, Long sessionId) {
        return queueTokenService.isValidToken(token, userId, sessionId);
    }
}
