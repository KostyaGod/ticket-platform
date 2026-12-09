package dev.kostya.ticketplatform.payment.repositories;

import dev.kostya.ticketplatform.payment.entity.Payment;
import dev.kostya.ticketplatform.common.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findAllByOrderIdOrderByCreatedAtDesc(Long orderId);

    Optional<Payment> findFirstByOrderIdAndPaymentStatusIn(
            Long orderId,
            Collection<PaymentStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p FROM Payment p
        WHERE p.orderId = :orderId
          AND p.paymentStatus IN :statuses
        ORDER BY p.createdAt DESC
        """)
    List<Payment> findAllForUpdateByOrderIdAndPaymentStatusIn(
            @Param("orderId") Long orderId,
            @Param("statuses") Collection<PaymentStatus> statuses
    );

    boolean existsByOrderIdAndPaymentStatus(
            Long orderId,
            PaymentStatus paymentStatus
    );

    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(:orderId)", nativeQuery = true)
    Integer acquireOrderPaymentLock(@Param("orderId") Long orderId);
}
