package dev.kostya.ticketplatform.common.enums;

public enum Permission {
    INFRASTRUCTURE_READ,
    INFRASTRUCTURE_WRITE,

    EVENT_READ,
    EVENT_WRITE,

    TICKET_READ,
    TICKET_WRITE,

    ORDER_READ,
    ORDER_SELL,
    ORDER_REFUND,

    ANALYTICS_READ,

    ORGANIZATION_READ,
    ORGANIZATION_WRITE,
    USER_MANAGE
}
