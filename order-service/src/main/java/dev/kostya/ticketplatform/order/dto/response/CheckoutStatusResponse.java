package dev.kostya.ticketplatform.order.dto.response;

import dev.kostya.ticketplatform.order.enums.OrderStatus;

import java.math.BigDecimal;
import java.util.List;

public record CheckoutStatusResponse(
        String orderNumber,
        BigDecimal totalAmount,
        OrderStatus orderStatus,
        String failureReason,
        List<TicketResponse> tickets
) {
}
