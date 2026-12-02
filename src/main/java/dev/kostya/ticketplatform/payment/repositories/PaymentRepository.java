package dev.kostya.ticketplatform.payment.repositories;

import dev.kostya.ticketplatform.payment.entity.Payment;
import dev.kostya.ticketplatform.common.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findAllByOrderIdOrderByCreatedAtDesc(Long orderId);

    Optional<Payment> findFirstByOrderIdAndPaymentStatusIn(
            Long orderId,
            Collection<PaymentStatus> statuses
    );

    boolean existsByOrderIdAndPaymentStatus(
            Long orderId,
            PaymentStatus paymentStatus
    );
}
