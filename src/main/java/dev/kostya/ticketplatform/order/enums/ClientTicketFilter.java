package dev.kostya.ticketplatform.order.enums;

public enum ClientTicketFilter {
    UPCOMING,  // ACTIVE и сеанс ещё не начался
    PAST,      // ACTIVE и сеанс уже прошёл
    REFUNDED,  // возвращённые клиентом или кассиром
    ALL        // все купленные и возвращённые (без отменённых попыток оплаты)
}
