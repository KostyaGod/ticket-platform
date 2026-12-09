package dev.kostya.ticketplatform.payment.services;

import dev.kostya.ticketplatform.common.enums.PaymentStatus;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.payment.dto.request.PaymentCreateRequest;
import dev.kostya.ticketplatform.payment.dto.response.PaymentResponse;
import dev.kostya.ticketplatform.payment.entity.Payment;
import dev.kostya.ticketplatform.payment.entity.ProcessedRefundEvent;
import dev.kostya.ticketplatform.payment.gateway.PaymentGateway;
import dev.kostya.ticketplatform.payment.gateway.PaymentGatewayResult;
import dev.kostya.ticketplatform.payment.mapper.PaymentMapper;
import dev.kostya.ticketplatform.payment.repositories.PaymentRepository;
import dev.kostya.ticketplatform.payment.repositories.ProcessedRefundEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private static final int MAX_FAILURE_REASON_LENGTH = 255;
    private static final List<PaymentStatus> PAID_STATUSES = List.of(
            PaymentStatus.SUCCEEDED,
            PaymentStatus.PARTIALLY_REFUNDED,
            PaymentStatus.REFUNDED
    );

    private final PaymentRepository repository;
    private final ProcessedRefundEventRepository processedRefundEventRepository;
    private final PaymentGateway paymentGateway;
    private final PaymentMapper mapper;

    @Transactional
    @Override
    public PaymentResponse processPayment(PaymentCreateRequest request) {
        repository.acquireOrderPaymentLock(request.orderId());

        List<Payment> existingPaid = repository.findAllForUpdateByOrderIdAndPaymentStatusIn(
                request.orderId(),
                PAID_STATUSES
        );
        if (!existingPaid.isEmpty()) {
            return mapper.toResponse(existingPaid.getFirst());
        }

        Payment payment = mapper.toEntity(request);

        payment = repository.save(payment);

        boolean shouldFail = Boolean.TRUE.equals(request.simulateFailure());
        PaymentGatewayResult result = paymentGateway.charge(
                request.orderId(),
                request.amount(),
                request.paymentMethod(),
                shouldFail
        );

        if (result.success()) {
            payment.setPaymentStatus(PaymentStatus.SUCCEEDED);
            payment.setExternalTransactionId(result.externalTransactionId());
        } else {
            payment.setPaymentStatus(PaymentStatus.FAILED);
            payment.setFailureReason(truncate(result.failureReason()));
        }

        return mapper.toResponse(payment);
    }

    @Transactional
    @Override
    public PaymentResponse refundOrderPayment(Long orderId, BigDecimal refundAmount) {
        return refundOrderPayment(null, orderId, refundAmount);
    }

    @Transactional
    @Override
    public PaymentResponse refundOrderPayment(UUID refundEventId, Long orderId, BigDecimal refundAmount) {
        if (refundAmount == null || refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Refund amount must be positive");
        }

        repository.acquireOrderPaymentLock(orderId);

        if (refundEventId != null && processedRefundEventRepository.existsById(refundEventId)) {
            Payment existing = repository
                    .findFirstByOrderIdAndPaymentStatusIn(orderId, PAID_STATUSES)
                    .orElseThrow(() -> new EntityNotFoundException("Payment for order", orderId));
            return mapper.toResponse(existing);
        }

        Payment payment = repository
                .findAllForUpdateByOrderIdAndPaymentStatusIn(
                        orderId,
                        List.of(PaymentStatus.SUCCEEDED, PaymentStatus.PARTIALLY_REFUNDED)
                )
                .stream()
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Refundable payment for order", orderId));

        BigDecimal currentRefunded = payment.getRefundedAmount() != null
                ? payment.getRefundedAmount()
                : BigDecimal.ZERO;
        BigDecimal newRefundedTotal = currentRefunded.add(refundAmount);
        if (newRefundedTotal.compareTo(payment.getAmount()) > 0) {
            throw new BadRequestException("Refund amount exceeds remaining refundable payment amount");
        }

        PaymentGatewayResult result = paymentGateway.refund(
                payment.getExternalTransactionId(),
                refundAmount
        );

        if (!result.success()) {
            throw new BadRequestException("Refund failed: " + result.failureReason());
        }

        payment.setRefundedAmount(newRefundedTotal);
        payment.setPaymentStatus(
                newRefundedTotal.compareTo(payment.getAmount()) >= 0
                        ? PaymentStatus.REFUNDED
                        : PaymentStatus.PARTIALLY_REFUNDED
        );

        if (refundEventId != null) {
            processedRefundEventRepository.save(new ProcessedRefundEvent(refundEventId, orderId, refundAmount));
        }

        return mapper.toResponse(payment);
    }

    private String truncate(String value) {
        if (value == null || value.length() <= MAX_FAILURE_REASON_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_FAILURE_REASON_LENGTH);
    }

    @Transactional(readOnly = true)
    @Override
    public List<PaymentResponse> getPaymentsByOrderId(Long orderId) {
        return mapper.toResponseList(
                repository.findAllByOrderIdOrderByCreatedAtDesc(orderId)
        );
    }
}
