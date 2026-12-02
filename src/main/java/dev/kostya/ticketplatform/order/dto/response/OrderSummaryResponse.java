package dev.kostya.ticketplatform.order.dto.response;


import dev.kostya.ticketplatform.common.dto.base.EntityAuditMetadata;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderSummaryResponse(
        Long id,
        String orderNumber,
        Long userId,
        BigDecimal totalAmount,
        BigDecimal refundedAmount,
        OrderStatus orderStatus,
        Instant expiresAt,
        EntityAuditMetadata<Order> auditMetadata
) {
}
