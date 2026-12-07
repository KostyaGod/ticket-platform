package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringOrderLifecycleEventPublisher implements OrderLifecycleEventPublisher {
    public final ApplicationEventPublisher eventPublisher;

    @Override
    public void publishOrderPaid(OrderPaidEvent event) {
        eventPublisher.publishEvent(event);
    }
}
