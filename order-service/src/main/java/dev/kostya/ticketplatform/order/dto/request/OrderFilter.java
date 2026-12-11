package dev.kostya.ticketplatform.order.dto.request;

import dev.kostya.ticketplatform.common.dto.base.InstantRange;
import dev.kostya.ticketplatform.order.enums.OrderStatus;

import java.time.Instant;

public record OrderFilter(
       String orderNumber,
       Long userId,
       Long cashierId,
       OrderStatus orderStatus,
       InstantRange createdAtRange
) {
    public OrderFilter {
        orderNumber = (orderNumber == null) ? null : orderNumber.trim();
    }
}
