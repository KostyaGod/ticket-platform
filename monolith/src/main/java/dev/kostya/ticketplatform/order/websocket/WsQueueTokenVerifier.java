package dev.kostya.ticketplatform.order.websocket;

public interface WsQueueTokenVerifier {
    boolean isWaitingRoomEnabled();

    boolean isValidToken(String token, Long userId, Long sessionId);
}
