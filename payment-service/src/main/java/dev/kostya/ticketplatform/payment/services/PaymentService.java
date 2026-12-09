package dev.kostya.ticketplatform.payment.services;

import dev.kostya.ticketplatform.payment.dto.request.PaymentCreateRequest;
import dev.kostya.ticketplatform.payment.dto.response.PaymentResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;


public interface PaymentService {
    PaymentResponse processPayment(PaymentCreateRequest request);

    PaymentResponse refundOrderPayment(Long orderId, BigDecimal refundAmount);

    PaymentResponse refundOrderPayment(UUID refundEventId, Long orderId, BigDecimal refundAmount);

    List<PaymentResponse> getPaymentsByOrderId(Long orderId);
}
