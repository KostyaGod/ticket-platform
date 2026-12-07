package dev.kostya.ticketplatform.order.dto.response;

import dev.kostya.ticketplatform.order.enums.OrderStatus;

import java.math.BigDecimal;

public record CheckoutAcceptedResponse(
        String orderNumber,
        BigDecimal totalAmount,
        OrderStatus orderStatus
) {
}
