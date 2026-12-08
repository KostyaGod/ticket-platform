package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import dev.kostya.ticketplatform.common.messaging.RabbitEventSender;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
public class RabbitOrderLifecycleEventPublisher implements OrderLifecycleEventPublisher {

    private final RabbitEventSender eventSender;

    @Override
    public void publishOrderPaid(OrderPaidEvent event) {
        eventSender.sendAfterCommit(RabbitConfig.RK_ORDER_PAID, event);
    }
}