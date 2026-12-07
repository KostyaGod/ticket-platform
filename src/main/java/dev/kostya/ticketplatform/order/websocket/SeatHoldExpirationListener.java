package dev.kostya.ticketplatform.order.websocket;

import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.repositories.TicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class SeatHoldExpirationListener implements MessageListener {
    private static final Pattern HOLD_TICKET_KEY_PATTEN = Pattern.compile(
            "^hold:\\{session:(\\d+)\\}:ticket:(\\d+)$"
    );

    private final TicketRepository ticketRepository;
    private final SeatMapBroadcaster seatMapBroadcaster;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String expiredKey = new String(message.getBody(), StandardCharsets.UTF_8);
            Matcher matcher = HOLD_TICKET_KEY_PATTEN.matcher(expiredKey);
            if (!matcher.matches()) {
                return;
            }
            Long sessionId = Long.valueOf(matcher.group(1));
            Long ticketId = Long.valueOf(matcher.group(2));

            ticketRepository.findById(ticketId)
                    .filter(ticket -> ticket.getTicketStatus() == TicketStatus.AVAILABLE)
                    .ifPresent(ticket -> {
                        seatMapBroadcaster.broadcastSingle(
                                sessionId,
                                ticketId,
                                SeatMapItemStatus.AVAILABLE,
                                null
                        );
                        log.debug("Broadcasted AVAILABLE for ticket {} on session {} after Redis hold expiry",
                                ticketId, sessionId);
                    });
        } catch (Exception ex) {
            log.warn("Failed to process Redis key expiration event: {}", ex.getMessage(), ex);
        }
    }
}
