package dev.kostya.ticketplatform.order.enums;

public enum OrderStatus {
    PENDING_PAYMENT,
    PAID,
    PARTIALLY_REFUNDED,
    REFUNDED,
    FAILED,
    CANCELLED,
    EXPIRED
}
