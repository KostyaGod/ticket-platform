package dev.kostya.ticketplatform.order.events;

import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;

public interface OrderLifecycleEventPublisher {
    void publishOrderPaid(OrderPaidEvent event);
}
