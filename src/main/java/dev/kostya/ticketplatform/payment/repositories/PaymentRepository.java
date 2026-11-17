package dev.kostya.ticketplatform.payment.repositories;

import dev.kostya.ticketplatform.payment.entity.Payment;
import dev.kostya.ticketplatform.payment.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findAllByOrderIdOrderByCreatedAtDesc(Long orderId);

    Optional<Payment> findFirstByOrderIdAndPaymentStatus(Long orderId, PaymentStatus paymentStatus);
}
