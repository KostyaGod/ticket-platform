package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderItem;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.OrderItemStatus;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.events.OrderLifecycleEventPublisher;
import dev.kostya.ticketplatform.order.events.OrderPaymentEventPublisher;
import dev.kostya.ticketplatform.order.repositories.OrderRepository;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.websocket.SeatMapBroadcaster;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderPaymentCallbackServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderPaymentEventPublisher eventPublisher;
    @Mock
    private SeatMapBroadcaster seatMapBroadcaster;
    @Mock
    private SeatHoldRepository seatHoldRepository;
    @Spy
    private MeterRegistry meterRegistry = new SimpleMeterRegistry();

    @InjectMocks
    private OrderPaymentCallbackService callbackService;

    @Mock
    private OrderLifecycleEventPublisher lifecycleEventPublisher;

    @Test
    void handlePaymentSucceeded_pendingOrder_marksPaidAndSoldAndReturnsHoldReleaseData() {
        Order order = createOrderWithTwoItems(OrderStatus.PENDING_PAYMENT, TicketStatus.RESERVED, OrderItemStatus.PENDING);
        order.setCashierId(77L);
        stubLockedOrder(100L, order);

        Optional<OrderPaymentCallbackService.HoldReleaseDate> result = callbackService.handlePaymentSucceeded(100L);

        ArgumentCaptor<OrderPaidEvent> paidCaptor = ArgumentCaptor.forClass(OrderPaidEvent.class);
        verify(lifecycleEventPublisher).publishOrderPaid(paidCaptor.capture());
        assertEquals(100L, paidCaptor.getValue().orderId());
        assertEquals(10L, paidCaptor.getValue().sessionId());
        assertEquals(5L, paidCaptor.getValue().userId());
        assertEquals(77L, paidCaptor.getValue().cashierId());
        assertTrue(result.isPresent());
        assertEquals(10L, result.get().sessionId());
        assertEquals(77L, result.get().holdOwnerId());
        assertEquals(List.of(1000L, 1001L), result.get().ticketIds());
        assertEquals(OrderStatus.PAID, order.getOrderStatus());
        assertNull(order.getFailureReason());
        assertTrue(order.getItems().stream().allMatch(i -> i.getItemStatus() == OrderItemStatus.ACTIVE));
        assertTrue(order.getItems().stream().allMatch(i -> i.getTicket().getTicketStatus() == TicketStatus.SOLD));
    }

    @Test
    void handlePaymentSucceeded_alreadyPaid_isIdempotent() {
        Order order = createOrderWithTwoItems(OrderStatus.PAID, TicketStatus.SOLD, OrderItemStatus.ACTIVE);
        stubLockedOrder(100L, order);

        Optional<OrderPaymentCallbackService.HoldReleaseDate> result = callbackService.handlePaymentSucceeded(100L);

        assertTrue(result.isEmpty());
        verifyNoInteractions(eventPublisher);
        verifyNoInteractions(lifecycleEventPublisher);
    }

    @Test
    void handlePaymentSucceeded_latePaymentOnExpiredOrder_recoversWhenAllTicketsAvailable() {
        Order order = createOrderWithTwoItems(OrderStatus.EXPIRED, TicketStatus.AVAILABLE, OrderItemStatus.CANCELLED);
        order.setFailureReason("Payment timeout expired");
        stubLockedOrder(100L, order);

        Optional<OrderPaymentCallbackService.HoldReleaseDate> result = callbackService.handlePaymentSucceeded(100L);

        assertTrue(result.isPresent());
        assertEquals(OrderStatus.PAID, order.getOrderStatus());
        assertNull(order.getFailureReason());
        assertTrue(order.getItems().stream().allMatch(i -> i.getItemStatus() == OrderItemStatus.ACTIVE));
        assertTrue(order.getItems().stream().allMatch(i -> i.getTicket().getTicketStatus() == TicketStatus.SOLD));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void handlePaymentSucceeded_latePaymentOnExpiredOrder_triggersAutoRefundWhenTicketAlreadyTaken() {
        Order order = createOrderWithTwoItems(OrderStatus.EXPIRED, TicketStatus.AVAILABLE, OrderItemStatus.CANCELLED);
        order.getItems().get(1).getTicket().setTicketStatus(TicketStatus.SOLD);
        stubLockedOrder(100L, order);

        Optional<OrderPaymentCallbackService.HoldReleaseDate> result = callbackService.handlePaymentSucceeded(100L);

        assertTrue(result.isEmpty());
        assertEquals(OrderStatus.EXPIRED, order.getOrderStatus());

        ArgumentCaptor<RefundRequestedEvent> captor = ArgumentCaptor.forClass(RefundRequestedEvent.class);
        verify(eventPublisher).publishRefundRequested(captor.capture());
        assertEquals(100L, captor.getValue().orderId());
        assertTrue(captor.getValue().orderItemIds().isEmpty());
        assertEquals(new BigDecimal("2500.00"), captor.getValue().refundAmount());
        verifyNoInteractions(lifecycleEventPublisher);
    }

    @Test
    void handlePaymentFailed_truncatesLongFailureReasonAndReleasesReservedTickets() {
        Order order = createOrderWithTwoItems(OrderStatus.PENDING_PAYMENT, TicketStatus.RESERVED, OrderItemStatus.PENDING);
        stubLockedOrder(100L, order);
        String longReason = "X".repeat(300);

        callbackService.handlePaymentFailed(100L, longReason);

        assertEquals(OrderStatus.FAILED, order.getOrderStatus());
        assertEquals(255, order.getFailureReason().length());
        assertTrue(order.getItems().stream().allMatch(i -> i.getItemStatus() == OrderItemStatus.CANCELLED));
        assertTrue(order.getItems().stream().allMatch(i -> i.getTicket().getTicketStatus() == TicketStatus.AVAILABLE));
    }

    @Test
    void expirePendingOrder_cancelsPendingOrderAndReleasesTickets() {
        Order order = createOrderWithTwoItems(OrderStatus.PENDING_PAYMENT, TicketStatus.RESERVED, OrderItemStatus.PENDING);
        stubLockedOrder(100L, order);

        callbackService.expirePendingOrder(100L);

        assertEquals(OrderStatus.EXPIRED, order.getOrderStatus());
        assertEquals("Payment timeout expired", order.getFailureReason());
        assertTrue(order.getItems().stream().allMatch(i -> i.getTicket().getTicketStatus() == TicketStatus.AVAILABLE));
    }

    @Test
    void handleRefundSucceeded_partialThenFullRefund_updatesRefundedAmountAndOrderStatus() {
        Order order = createOrderWithTwoItems(OrderStatus.PAID, TicketStatus.SOLD, OrderItemStatus.ACTIVE);
        order.getItems().get(0).setItemStatus(OrderItemStatus.REFUND_PENDING);
        stubLockedOrder(100L, order);

        callbackService.handleRefundSucceeded(100L, List.of(1L));

        assertEquals(OrderItemStatus.REFUNDED, order.getItems().get(0).getItemStatus());
        assertEquals(TicketStatus.AVAILABLE, order.getItems().get(0).getTicket().getTicketStatus());
        assertEquals(new BigDecimal("1000.00"), order.getRefundedAmount());
        assertEquals(OrderStatus.PARTIALLY_REFUNDED, order.getOrderStatus());

        order.getItems().get(1).setItemStatus(OrderItemStatus.REFUND_PENDING);
        callbackService.handleRefundSucceeded(100L, List.of(2L));

        assertEquals(OrderItemStatus.REFUNDED, order.getItems().get(1).getItemStatus());
        assertEquals(TicketStatus.AVAILABLE, order.getItems().get(1).getTicket().getTicketStatus());
        assertEquals(new BigDecimal("2500.00"), order.getRefundedAmount());
        assertEquals(OrderStatus.REFUNDED, order.getOrderStatus());
    }

    @Test
    void handleRefundFailed_revertsPendingItemsBackToActiveAndKeepsTicketsSold() {
        Order order = createOrderWithTwoItems(OrderStatus.PAID, TicketStatus.SOLD, OrderItemStatus.REFUND_PENDING);
        stubLockedOrder(100L, order);

        callbackService.handleRefundFailed(100L, List.of(1L), "Gateway timeout");

        assertEquals(OrderItemStatus.ACTIVE, order.getItems().get(0).getItemStatus());
        assertEquals(OrderItemStatus.REFUND_PENDING, order.getItems().get(1).getItemStatus());
        assertEquals(TicketStatus.SOLD, order.getItems().get(0).getTicket().getTicketStatus());
    }

    private void stubLockedOrder(Long orderId, Order order) {
        when(orderRepository.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(orderRepository.findWithItemsAndTicketsById(orderId)).thenReturn(Optional.of(order));
    }

    private Order createOrderWithTwoItems(OrderStatus orderStatus, TicketStatus ticketStatus, OrderItemStatus itemStatus) {
        Order order = new Order();
        order.setId(100L);
        order.setUserId(5L);
        order.setOrderNumber("ORD-100");
        order.setOrderStatus(orderStatus);
        order.setTotalAmount(new BigDecimal("2500.00"));
        order.setRefundedAmount(BigDecimal.ZERO);

        Ticket t1 = new Ticket();
        t1.setId(1000L);
        t1.setTicketStatus(ticketStatus);
        OrderItem item1 = new OrderItem();
        item1.setId(1L);
        item1.setEventSessionId(10L);
        item1.setTicket(t1);
        item1.setPrice(new BigDecimal("1000.00"));
        item1.setItemStatus(itemStatus);

        Ticket t2 = new Ticket();
        t2.setId(1001L);
        t2.setTicketStatus(ticketStatus);
        OrderItem item2 = new OrderItem();
        item2.setId(2L);
        item2.setEventSessionId(10L);
        item2.setTicket(t2);
        item2.setPrice(new BigDecimal("1500.00"));
        item2.setItemStatus(itemStatus);

        order.addItem(item1);
        order.addItem(item2);
        return order;
    }
}
