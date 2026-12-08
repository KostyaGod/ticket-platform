package dev.kostya.ticketplatform.order.dto.response;

import dev.kostya.ticketplatform.common.dto.base.EntityAuditMetadata;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderDetailsResponse(
        Long id,
        String orderNumber,
        Long userId,
        Long cashierId,
        BigDecimal totalAmount,
        BigDecimal refundedAmount,
        OrderStatus orderStatus,
        String failureReason,
        Instant expiresAt,
        List<OrderItemResponse> items,
        EntityAuditMetadata<Order> auditMetadata
) {
}
