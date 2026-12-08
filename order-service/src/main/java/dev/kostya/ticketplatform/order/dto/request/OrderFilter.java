package dev.kostya.ticketplatform.order.dto.request;

import dev.kostya.ticketplatform.common.dto.base.Range;
import dev.kostya.ticketplatform.order.enums.OrderStatus;

import java.time.Instant;

public record OrderFilter(
       String orderNumber,
       Long userId,
       Long cashierId,
       OrderStatus orderStatus,
       Range<Instant> createdAtRange
) {
    public OrderFilter {
        orderNumber = (orderNumber == null) ? null : orderNumber.trim();
    }
}
