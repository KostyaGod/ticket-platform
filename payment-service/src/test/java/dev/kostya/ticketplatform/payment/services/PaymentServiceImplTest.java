package dev.kostya.ticketplatform.payment.services;

import dev.kostya.ticketplatform.common.enums.PaymentMethod;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentRepository repository;
    @Mock
    private ProcessedRefundEventRepository processedRefundEventRepository;
    @Mock
    private PaymentGateway paymentGateway;
    @Mock
    private PaymentMapper mapper;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    @Test
    void processPayment_existingSucceededPayment_returnsExistingIdempotentlyWithoutChargingAgain() {
        PaymentCreateRequest request = new PaymentCreateRequest(100L, new BigDecimal("1500.00"), PaymentMethod.CARD, false);
        Payment existing = new Payment();
        existing.setId(1L);
        existing.setOrderId(100L);
        existing.setPaymentStatus(PaymentStatus.SUCCEEDED);
        PaymentResponse expected = new PaymentResponse(existing);

        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any()))
                .thenReturn(List.of(existing));
        when(mapper.toResponse(existing)).thenReturn(expected);

        PaymentResponse result = paymentService.processPayment(request);

        assertSame(expected, result);
        verify(repository).acquireOrderPaymentLock(100L);
        verifyNoInteractions(paymentGateway);
        verify(repository, never()).save(any());
    }

    @Test
    void processPayment_gatewaySuccess_marksSucceededAndStoresExternalId() {
        PaymentCreateRequest request = new PaymentCreateRequest(100L, new BigDecimal("1500.00"), PaymentMethod.CARD, false);
        Payment payment = new Payment();
        payment.setId(10L);
        payment.setOrderId(100L);
        payment.setAmount(new BigDecimal("1500.00"));
        payment.setPaymentMethod(PaymentMethod.CARD);

        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(List.of());
        when(mapper.toEntity(request)).thenReturn(payment);
        when(repository.save(payment)).thenReturn(payment);
        when(paymentGateway.charge(100L, new BigDecimal("1500.00"), PaymentMethod.CARD, false))
                .thenReturn(PaymentGatewayResult.success("EXT-TX-123"));
        when(mapper.toResponse(payment)).thenAnswer(inv -> new PaymentResponse(inv.getArgument(0)));

        PaymentResponse result = paymentService.processPayment(request);

        verify(repository).acquireOrderPaymentLock(100L);
        assertEquals(PaymentStatus.SUCCEEDED, result.paymentStatus());
        assertEquals("EXT-TX-123", result.externalTransactionId());
        assertNull(result.failureReason());
    }

    @Test
    void processPayment_gatewayFailure_marksFailedAndTruncatesLongReason() {
        PaymentCreateRequest request = new PaymentCreateRequest(100L, new BigDecimal("1500.00"), PaymentMethod.CARD, true);
        Payment payment = new Payment();
        payment.setId(10L);
        payment.setOrderId(100L);
        payment.setAmount(new BigDecimal("1500.00"));
        payment.setPaymentMethod(PaymentMethod.CARD);
        String longError = "E".repeat(400);

        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(List.of());
        when(mapper.toEntity(request)).thenReturn(payment);
        when(repository.save(payment)).thenReturn(payment);
        when(paymentGateway.charge(100L, new BigDecimal("1500.00"), PaymentMethod.CARD, true))
                .thenReturn(PaymentGatewayResult.failure(longError));
        when(mapper.toResponse(payment)).thenAnswer(inv -> new PaymentResponse(inv.getArgument(0)));

        PaymentResponse result = paymentService.processPayment(request);

        assertEquals(PaymentStatus.FAILED, result.paymentStatus());
        assertEquals(255, result.failureReason().length());
    }

    @Test
    void refundOrderPayment_nonPositiveAmount_throwsBadRequestException() {
        assertThrows(BadRequestException.class,
                () -> paymentService.refundOrderPayment(100L, BigDecimal.ZERO));
        assertThrows(BadRequestException.class,
                () -> paymentService.refundOrderPayment(100L, new BigDecimal("-10.00")));
        assertThrows(BadRequestException.class,
                () -> paymentService.refundOrderPayment(100L, null));

        verifyNoInteractions(repository, processedRefundEventRepository, paymentGateway);
    }

    @Test
    void refundOrderPayment_noRefundablePayment_throwsEntityNotFoundException() {
        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(List.of());

        assertThrows(EntityNotFoundException.class,
                () -> paymentService.refundOrderPayment(100L, new BigDecimal("500.00")));
    }

    @Test
    void refundOrderPayment_exceedsRemainingAmount_throwsBadRequestException() {
        Payment payment = new Payment();
        payment.setId(10L);
        payment.setOrderId(100L);
        payment.setAmount(new BigDecimal("1000.00"));
        payment.setRefundedAmount(new BigDecimal("600.00"));
        payment.setPaymentStatus(PaymentStatus.PARTIALLY_REFUNDED);

        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(List.of(payment));

        assertThrows(BadRequestException.class,
                () -> paymentService.refundOrderPayment(100L, new BigDecimal("400.01")));
        verifyNoInteractions(paymentGateway);
    }

    @Test
    void refundOrderPayment_partialThenFullRefund_updatesStatusAndAmount() {
        Payment payment = new Payment();
        payment.setId(10L);
        payment.setOrderId(100L);
        payment.setAmount(new BigDecimal("1000.00"));
        payment.setRefundedAmount(BigDecimal.ZERO);
        payment.setPaymentStatus(PaymentStatus.SUCCEEDED);
        payment.setExternalTransactionId("EXT-TX-1");

        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(List.of(payment));
        when(paymentGateway.refund(eq("EXT-TX-1"), any(BigDecimal.class)))
                .thenReturn(PaymentGatewayResult.success("REFUND-1"));
        when(mapper.toResponse(payment)).thenAnswer(inv -> new PaymentResponse(inv.getArgument(0)));

        PaymentResponse first = paymentService.refundOrderPayment(100L, new BigDecimal("400.00"));
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, first.paymentStatus());
        assertEquals(new BigDecimal("400.00"), first.refundedAmount());

        PaymentResponse second = paymentService.refundOrderPayment(100L, new BigDecimal("600.00"));
        assertEquals(PaymentStatus.REFUNDED, second.paymentStatus());
        assertEquals(new BigDecimal("1000.00"), second.refundedAmount());
    }

    @Test
    void refundOrderPayment_withEventId_recordsProcessedEventAndDeduplicatesRedelivery() {
        UUID eventId = UUID.randomUUID();
        Payment payment = new Payment();
        payment.setId(10L);
        payment.setOrderId(100L);
        payment.setAmount(new BigDecimal("1000.00"));
        payment.setRefundedAmount(BigDecimal.ZERO);
        payment.setPaymentStatus(PaymentStatus.SUCCEEDED);
        payment.setExternalTransactionId("EXT-TX-1");

        when(processedRefundEventRepository.existsById(eventId)).thenReturn(false).thenReturn(true);
        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(List.of(payment));
        when(repository.findFirstByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(Optional.of(payment));
        when(paymentGateway.refund("EXT-TX-1", new BigDecimal("400.00")))
                .thenReturn(PaymentGatewayResult.success("REFUND-1"));
        when(mapper.toResponse(payment)).thenAnswer(inv -> new PaymentResponse(inv.getArgument(0)));

        PaymentResponse first = paymentService.refundOrderPayment(eventId, 100L, new BigDecimal("400.00"));
        PaymentResponse duplicate = paymentService.refundOrderPayment(eventId, 100L, new BigDecimal("400.00"));

        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, first.paymentStatus());
        assertEquals(new BigDecimal("400.00"), first.refundedAmount());
        assertEquals(new BigDecimal("400.00"), duplicate.refundedAmount());
        verify(paymentGateway, times(1)).refund("EXT-TX-1", new BigDecimal("400.00"));
        verify(processedRefundEventRepository, times(1)).save(any(ProcessedRefundEvent.class));
    }

    @Test
    void refundOrderPayment_gatewayFailure_throwsBadRequestExceptionWithoutMutatingPayment() {
        Payment payment = new Payment();
        payment.setId(10L);
        payment.setOrderId(100L);
        payment.setAmount(new BigDecimal("1000.00"));
        payment.setRefundedAmount(BigDecimal.ZERO);
        payment.setPaymentStatus(PaymentStatus.SUCCEEDED);
        payment.setExternalTransactionId("EXT-TX-1");

        when(repository.findAllForUpdateByOrderIdAndPaymentStatusIn(eq(100L), any())).thenReturn(List.of(payment));
        when(paymentGateway.refund("EXT-TX-1", new BigDecimal("500.00")))
                .thenReturn(PaymentGatewayResult.failure("Provider unavailable"));

        assertThrows(BadRequestException.class,
                () -> paymentService.refundOrderPayment(100L, new BigDecimal("500.00")));

        assertEquals(BigDecimal.ZERO, payment.getRefundedAmount());
        assertEquals(PaymentStatus.SUCCEEDED, payment.getPaymentStatus());
        verify(processedRefundEventRepository, never()).save(any());
    }
}
