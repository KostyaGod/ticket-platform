package dev.kostya.ticketplatform.order.websocket;

import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;
import dev.kostya.ticketplatform.order.websocket.dto.SeatMapUpdateMessage;
import dev.kostya.ticketplatform.order.websocket.dto.SeatMapUpdateMessage.SeatStatusChange;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Collection;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class SeatMapBroadcaster {
    private final SimpMessagingTemplate messagingTemplate;

    public void broadcastSingle(
            Long sessionId,
            Long ticketId,
            SeatMapItemStatus status,
            Long holdOwnerId
    ) {
        broadcastChanges(sessionId, List.of(new SeatStatusChange(ticketId, status, holdOwnerId)));
    }

    public void broadcastStatus(
            Long sessionId,
            Collection<Long> ticketIds,
            SeatMapItemStatus status,
            Long holdOwnerId
    ) {
        if (sessionId == null || ticketIds == null || ticketIds.isEmpty()) {
            return;
        }
        List<SeatStatusChange> changes = ticketIds.stream()
                .map(id -> new SeatStatusChange(id, status, holdOwnerId))
                .toList();
        broadcastChanges(sessionId, changes);
    }

    public void broadcastChanges(Long sessionId, List<SeatStatusChange> changes) {
        if (sessionId == null || changes == null || changes.isEmpty()) {
            return;
        }
        String destination = "/topic/sessions/" + sessionId + "/seats";
        SeatMapUpdateMessage payload = SeatMapUpdateMessage.of(sessionId, changes);

        Runnable sendAction = () -> {
            try {
                messagingTemplate.convertAndSend(destination, payload);
            } catch (Exception ex) {
                log.warn("Failed to broadcast seat map update to {}: {}", destination, ex.getMessage());
            }
        };

        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendAction.run();
                }
            });
            return;
        }
        sendAction.run();
    }
}
