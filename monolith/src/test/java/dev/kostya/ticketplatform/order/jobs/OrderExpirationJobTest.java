package dev.kostya.ticketplatform.order.jobs;

import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.integration.PaymentStatusProvider;
import dev.kostya.ticketplatform.order.repositories.OrderRepository;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.services.OrderPaymentCallbackService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderExpirationJobTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderPaymentCallbackService callbackService;
    @Mock
    private PaymentStatusProvider paymentStatusProvider;
    @Mock
    private SeatHoldRepository seatHoldRepository;

    @InjectMocks
    private OrderExpirationJob job;

    @Test
    void processExpiredPendingOrders_noExpiredOrders_doesNothing() {
        when(orderRepository.findExpiredOrdersIds(eq(OrderStatus.PENDING_PAYMENT), any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of());

        job.processExpiredPendingOrders();

        verifyNoInteractions(paymentStatusProvider, callbackService, seatHoldRepository);
    }

    @Test
    void processExpiredPendingOrders_reconcilesPaidRecoveryAndUnpaidExpiration() {
        when(orderRepository.findExpiredOrdersIds(eq(OrderStatus.PENDING_PAYMENT), any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(10L, 20L));

        when(paymentStatusProvider.hasSucceededPayment(10L)).thenReturn(true);
        when(callbackService.handlePaymentSucceeded(10L)).thenReturn(
                Optional.of(new OrderPaymentCallbackService.HoldReleaseDate(100L, 5L, List.of(1L, 2L)))
        );

        when(paymentStatusProvider.hasSucceededPayment(20L)).thenReturn(false);

        job.processExpiredPendingOrders();

        verify(callbackService).handlePaymentSucceeded(10L);
        verify(seatHoldRepository).releaseTickets(100L, 5L, List.of(1L, 2L));
        verify(callbackService).expirePendingOrder(20L);
    }

    @Test
    void processExpiredPendingOrders_continuesBatchWhenOneOrderFails() {
        when(orderRepository.findExpiredOrdersIds(eq(OrderStatus.PENDING_PAYMENT), any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(10L, 20L));

        when(paymentStatusProvider.hasSucceededPayment(10L)).thenThrow(new RuntimeException("DB error"));
        when(paymentStatusProvider.hasSucceededPayment(20L)).thenReturn(false);

        assertDoesNotThrow(() -> job.processExpiredPendingOrders());

        verify(callbackService).expirePendingOrder(20L);
    }

    @Test
    void processExpiredPendingOrders_redisFailureOnHoldReleaseIsSwallowed() {
        when(orderRepository.findExpiredOrdersIds(eq(OrderStatus.PENDING_PAYMENT), any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(10L));
        when(paymentStatusProvider.hasSucceededPayment(10L)).thenReturn(true);
        when(callbackService.handlePaymentSucceeded(10L)).thenReturn(
                Optional.of(new OrderPaymentCallbackService.HoldReleaseDate(100L, 5L, List.of(1L)))
        );
        doThrow(new RuntimeException("Redis down"))
                .when(seatHoldRepository).releaseTickets(100L, 5L, List.of(1L));

        assertDoesNotThrow(() -> job.processExpiredPendingOrders());
    }
}
