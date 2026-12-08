package dev.kostya.ticketplatform.payment.controllers;

import dev.kostya.ticketplatform.common.enums.PaymentStatus;
import dev.kostya.ticketplatform.payment.repositories.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/payments")
@RequiredArgsConstructor
public class InternalPaymentController {
    private final PaymentRepository paymentRepository;

    @GetMapping("/orders/{orderId}/succeeded")
    public boolean hasSucceededPayment(@PathVariable Long orderId) {
        return paymentRepository.existsByOrderIdAndPaymentStatus(orderId, PaymentStatus.SUCCEEDED);
    }
}
