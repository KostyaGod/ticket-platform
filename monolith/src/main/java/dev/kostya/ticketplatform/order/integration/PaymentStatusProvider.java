package dev.kostya.ticketplatform.order.integration;

public interface PaymentStatusProvider {
    boolean hasSucceededPayment(Long orderId);
}
