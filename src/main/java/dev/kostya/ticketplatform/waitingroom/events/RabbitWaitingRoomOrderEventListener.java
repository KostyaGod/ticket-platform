package dev.kostya.ticketplatform.waitingroom.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitWaitingRoomOrderEventListener {

    private final WaitingRoomProperties properties;
    private final WaitingRoomRepository waitingRoomRepository;

    @RabbitListener(queues = RabbitConfig.WAITINGROOM_ORDER_PAID_QUEUE)
    public void onOrderPaid(OrderPaidEvent event) {
        if (!properties.isEnabled()) {
            return;
        }
        if (event.cashierId() != null
                || event.userId() == null
                || event.sessionId() == null) {
            return;
        }
        try {
            waitingRoomRepository.releaseActiveSlot(event.sessionId(), event.userId());
            log.debug("Released waiting room slot via RabbitMQ for client {} on session {} after order {}",
                    event.userId(), event.sessionId(), event.orderId());
        } catch (Exception ex) {
            log.warn("Failed to release waiting room slot via RabbitMQ for user {} on session {} after order {}: {}",
                    event.userId(), event.sessionId(), event.orderId(), ex.getMessage(), ex);
        }
    }
}