package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.dto.base.EntityAuditMetadata;
import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.dto.request.CashierCheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.CheckoutRequest;
import dev.kostya.ticketplatform.order.dto.response.CheckoutAcceptedResponse;
import dev.kostya.ticketplatform.order.dto.response.CheckoutStatusResponse;
import dev.kostya.ticketplatform.order.dto.response.OrderDetailsResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketResponse;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderItem;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.enums.ClientTicketFilter;
import dev.kostya.ticketplatform.order.enums.OrderItemStatus;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.events.OrderPaymentEventPublisher;
import dev.kostya.ticketplatform.order.mapper.OrderMapper;
import dev.kostya.ticketplatform.order.repositories.OrderItemRepository;
import dev.kostya.ticketplatform.order.repositories.OrderRepository;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock
    private OrderTransactionHelper transactionHelper;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private SeatHoldRepository seatHoldRepository;
    @Mock
    private OrderPaymentEventPublisher eventPublisher;
    @Mock
    private OrderMapper orderMapper;
    @Mock
    private SessionSnapshotRepository sessionSnapshotRepository;
    @Mock
    private AccessGuard accessGuard;

    @InjectMocks
    private OrderServiceImpl orderService;

    @Test
    void checkout_cashPayment_throwsBadRequestException() {
        CheckoutRequest request = new CheckoutRequest(Set.of(10L), PaymentMethod.CASH, false);

        assertThrows(BadRequestException.class,
                () -> orderService.checkout(1L, 5L, request));

        verifyNoInteractions(seatHoldRepository, transactionHelper);
    }

    @Test
    void checkout_holdNotOwnedByUser_throwsConflictException() {
        CheckoutRequest request = new CheckoutRequest(Set.of(10L, 11L), PaymentMethod.CARD, false);
        when(seatHoldRepository.findFirstNotOwnedByUser(1L, 5L, Set.of(10L, 11L)))
                .thenReturn(Optional.of(11L));

        assertThrows(ConflictException.class,
                () -> orderService.checkout(1L, 5L, request));

        verifyNoInteractions(transactionHelper);
    }

    @Test
    void checkout_success_createsPendingOrderAndMapsAcceptedResponse() {
        CheckoutRequest request = new CheckoutRequest(Set.of(10L), PaymentMethod.CARD, false);
        OrderDetailsResponse details = new OrderDetailsResponse(
                100L, "ORD-20260601-AAA", 5L, null, new BigDecimal("1500.00"),
                BigDecimal.ZERO, OrderStatus.PENDING_PAYMENT, null, Instant.now(), List.of(), null
        );
        CheckoutAcceptedResponse accepted = new CheckoutAcceptedResponse(
                "ORD-20260601-AAA", new BigDecimal("1500.00"), OrderStatus.PENDING_PAYMENT
        );

        when(seatHoldRepository.findFirstNotOwnedByUser(1L, 5L, Set.of(10L))).thenReturn(Optional.empty());
        when(transactionHelper.createPendingOrder(1L, Set.of(10L), 5L, null, PaymentMethod.CARD, false))
                .thenReturn(details);
        when(orderMapper.toCheckoutAccepted(details)).thenReturn(accepted);

        CheckoutAcceptedResponse result = orderService.checkout(1L, 5L, request);

        assertSame(accepted, result);
    }

    @Test
    void cashierCheckout_cashAllowedAndPassesCashierAndCustomerIds() {
        CashierCheckoutRequest request = new CashierCheckoutRequest(Set.of(10L), PaymentMethod.CASH, 42L, false);
        OrderDetailsResponse details = new OrderDetailsResponse(
                101L, "ORD-20260601-BBB", 42L, 7L, new BigDecimal("1000.00"),
                BigDecimal.ZERO, OrderStatus.PENDING_PAYMENT, null, Instant.now(), List.of(), null
        );

        when(seatHoldRepository.findFirstNotOwnedByUser(1L, 7L, Set.of(10L))).thenReturn(Optional.empty());
        when(transactionHelper.createPendingOrder(1L, Set.of(10L), 42L, 7L, PaymentMethod.CASH, false))
                .thenReturn(details);

        OrderDetailsResponse result = orderService.cashierCheckout(1L, 7L, request);

        assertSame(details, result);
    }

    @Test
    void getCheckoutStatus_filtersOutPendingAndCancelledItems() {
        Order order = new Order();
        order.setOrderNumber("ORD-1");
        order.setTotalAmount(new BigDecimal("2000.00"));
        order.setOrderStatus(OrderStatus.PAID);

        OrderItem active = new OrderItem();
        active.setId(1L);
        active.setItemStatus(OrderItemStatus.ACTIVE);
        OrderItem pending = new OrderItem();
        pending.setId(2L);
        pending.setItemStatus(OrderItemStatus.PENDING);
        OrderItem cancelled = new OrderItem();
        cancelled.setId(3L);
        cancelled.setItemStatus(OrderItemStatus.CANCELLED);

        order.addItem(active);
        order.addItem(pending);
        order.addItem(cancelled);

        TicketResponse ticketResponse = new TicketResponse(
                1L, UUID.randomUUID(), OrderItemStatus.ACTIVE, new BigDecimal("1000.00"),
                10L, "Show", "Arena", "Hall 1", Instant.now(), 1, 2, "VIP"
        );

        when(orderRepository.findWithItemsByOrderNumberAndUserId("ORD-1", 5L)).thenReturn(Optional.of(order));
        when(orderMapper.toClientTicket(active)).thenReturn(ticketResponse);

        CheckoutStatusResponse status = orderService.getCheckoutStatus(5L, "ORD-1");

        assertEquals(1, status.tickets().size());
        assertEquals("ORD-1", status.orderNumber());
        verify(orderMapper, times(1)).toClientTicket(active);
    }

    @Test
    void getMyTickets_defaultFilterUsesUpcomingAscendingSort() {
        when(orderItemRepository.findUpcomingByUserId(eq(5L), any(Instant.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        orderService.getMyTickets(5L, null, PageRequest.of(0, 10));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(orderItemRepository).findUpcomingByUserId(eq(5L), any(Instant.class), pageableCaptor.capture());
        Sort.Order sortOrder = pageableCaptor.getValue().getSort().getOrderFor("sessionStartAt");
        assertNotNull(sortOrder);
        assertEquals(Sort.Direction.ASC, sortOrder.getDirection());
    }

    @Test
    void getMyTickets_pastFilterUsesDescendingSort() {
        when(orderItemRepository.findPastByUserId(eq(5L), any(Instant.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        orderService.getMyTickets(5L, ClientTicketFilter.PAST, PageRequest.of(0, 10));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(orderItemRepository).findPastByUserId(eq(5L), any(Instant.class), pageableCaptor.capture());
        Sort.Order sortOrder = pageableCaptor.getValue().getSort().getOrderFor("sessionStartAt");
        assertNotNull(sortOrder);
        assertEquals(Sort.Direction.DESC, sortOrder.getDirection());
    }

    @Test
    void getMyTicketById_pendingItem_throwsEntityNotFoundException() {
        OrderItem pending = new OrderItem();
        pending.setId(9L);
        pending.setItemStatus(OrderItemStatus.PENDING);

        when(orderItemRepository.findByIdAndOrderUserId(9L, 5L)).thenReturn(Optional.of(pending));

        assertThrows(EntityNotFoundException.class, () -> orderService.getMyTicketById(5L, 9L));
    }

    @Test
    void refundMyTicket_sessionAlreadyStarted_throwsBadRequestException() {
        Order order = new Order();
        order.setId(100L);
        OrderItem item = new OrderItem();
        item.setId(9L);
        item.setSessionStartAt(Instant.now().minus(1, ChronoUnit.HOURS));

        when(orderItemRepository.findOrderIdByIdAndUserId(9L, 5L)).thenReturn(Optional.of(100L));
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderItemRepository.findWithOrderAndTicketByIdAndUserId(9L, 5L)).thenReturn(Optional.of(item));

        assertThrows(BadRequestException.class, () -> orderService.refundMyTicket(5L, 9L));
        verify(orderRepository).findByIdForUpdate(100L);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void refundMyTicket_success_marksRefundPendingAndPublishesEvent() {
        Order order = new Order();
        order.setId(100L);
        order.setOrderStatus(OrderStatus.PAID);

        OrderItem item = new OrderItem();
        item.setId(9L);
        item.setOrder(order);
        item.setItemStatus(OrderItemStatus.ACTIVE);
        item.setPrice(new BigDecimal("1200.00"));
        item.setSessionStartAt(Instant.now().plus(2, ChronoUnit.DAYS));

        TicketResponse ticketResponse = new TicketResponse(
                9L, UUID.randomUUID(), OrderItemStatus.REFUND_PENDING, new BigDecimal("1200.00"),
                10L, "Show", "Arena", "Hall 1", item.getSessionStartAt(), 1, 2, "VIP"
        );

        when(orderItemRepository.findOrderIdByIdAndUserId(9L, 5L)).thenReturn(Optional.of(100L));
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderItemRepository.findWithOrderAndTicketByIdAndUserId(9L, 5L)).thenReturn(Optional.of(item));
        when(orderMapper.toClientTicket(item)).thenReturn(ticketResponse);

        TicketResponse result = orderService.refundMyTicket(5L, 9L);

        assertSame(ticketResponse, result);
        assertEquals(OrderItemStatus.REFUND_PENDING, item.getItemStatus());
        verify(orderRepository).findByIdForUpdate(100L);
        ArgumentCaptor<RefundRequestedEvent> captor = ArgumentCaptor.forClass(RefundRequestedEvent.class);
        verify(eventPublisher).publishRefundRequested(captor.capture());
        assertEquals(100L, captor.getValue().orderId());
        assertEquals(List.of(9L), captor.getValue().orderItemIds());
        assertEquals(new BigDecimal("1200.00"), captor.getValue().refundAmount());
    }

    @Test
    void refundFullOrder_refundsOnlyActiveItemsAndSumsAmount() {
        Order order = new Order();
        order.setId(100L);
        order.setOrderStatus(OrderStatus.PARTIALLY_REFUNDED);

        OrderItem active1 = new OrderItem();
        active1.setId(1L);
        active1.setItemStatus(OrderItemStatus.ACTIVE);
        active1.setPrice(new BigDecimal("500.00"));

        OrderItem active2 = new OrderItem();
        active2.setId(2L);
        active2.setItemStatus(OrderItemStatus.ACTIVE);
        active2.setPrice(new BigDecimal("700.00"));

        OrderItem alreadyRefunded = new OrderItem();
        alreadyRefunded.setId(3L);
        alreadyRefunded.setItemStatus(OrderItemStatus.REFUNDED);
        alreadyRefunded.setPrice(new BigDecimal("300.00"));

        order.addItem(active1);
        order.addItem(active2);
        order.addItem(alreadyRefunded);

        OrderDetailsResponse details = new OrderDetailsResponse(
                100L, "ORD-1", 5L, null, new BigDecimal("1500.00"), new BigDecimal("300.00"),
                OrderStatus.PARTIALLY_REFUNDED, null, null, List.of(), new EntityAuditMetadata<>(order)
        );

        when(accessGuard.currentPrincipal()).thenReturn(new UserPrincipal(1L, Role.ROLE_ADMIN));
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderRepository.findWithItemsAndTicketsById(100L)).thenReturn(Optional.of(order));
        when(orderMapper.toDetails(order)).thenReturn(details);

        OrderDetailsResponse result = orderService.refundFullOrder(100L);

        assertSame(details, result);
        assertEquals(OrderItemStatus.REFUND_PENDING, active1.getItemStatus());
        assertEquals(OrderItemStatus.REFUND_PENDING, active2.getItemStatus());
        assertEquals(OrderItemStatus.REFUNDED, alreadyRefunded.getItemStatus());
        verify(orderRepository).findByIdForUpdate(100L);

        ArgumentCaptor<RefundRequestedEvent> captor = ArgumentCaptor.forClass(RefundRequestedEvent.class);
        verify(eventPublisher).publishRefundRequested(captor.capture());
        assertEquals(List.of(1L, 2L), captor.getValue().orderItemIds());
        assertEquals(new BigDecimal("1200.00"), captor.getValue().refundAmount());
    }

    @Test
    void refundFullOrder_notPaidOrder_throwsConflictException() {
        Order order = new Order();
        order.setId(100L);
        order.setOrderStatus(OrderStatus.PENDING_PAYMENT);

        when(accessGuard.currentPrincipal()).thenReturn(new UserPrincipal(1L, Role.ROLE_ADMIN));
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderRepository.findWithItemsAndTicketsById(100L)).thenReturn(Optional.of(order));

        assertThrows(ConflictException.class, () -> orderService.refundFullOrder(100L));
        verify(orderRepository).findByIdForUpdate(100L);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void refundFullOrder_noActiveItems_throwsConflictException() {
        Order order = new Order();
        order.setId(100L);
        order.setOrderStatus(OrderStatus.PAID);
        OrderItem pendingRefund = new OrderItem();
        pendingRefund.setId(1L);
        pendingRefund.setItemStatus(OrderItemStatus.REFUND_PENDING);
        order.addItem(pendingRefund);

        when(accessGuard.currentPrincipal()).thenReturn(new UserPrincipal(1L, Role.ROLE_ADMIN));
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderRepository.findWithItemsAndTicketsById(100L)).thenReturn(Optional.of(order));

        assertThrows(ConflictException.class, () -> orderService.refundFullOrder(100L));
        verify(orderRepository).findByIdForUpdate(100L);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void getOrderById_staffOnOwnVenue_checksOrderReadPermission() {
        UserPrincipal staff = new UserPrincipal(
                7L, Role.ROLE_STAFF, List.of(new AccessScope(100L, 200L, ScopedRole.CASHIER))
        );
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(10L);
        snapshot.setOrganizationId(100L);
        snapshot.setVenueId(200L);

        Order order = new Order();
        order.setId(100L);
        OrderItem item = new OrderItem();
        item.setEventSessionId(10L);
        order.addItem(item);

        OrderDetailsResponse expected = new OrderDetailsResponse(
                100L, "ORD-1", 5L, 7L, BigDecimal.TEN, BigDecimal.ZERO,
                OrderStatus.PAID, null, null, List.of(), null
        );

        when(orderRepository.findWithItemsAndTicketsById(100L)).thenReturn(Optional.of(order));
        when(accessGuard.currentPrincipal()).thenReturn(staff);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));
        when(orderMapper.toDetails(order)).thenReturn(expected);

        OrderDetailsResponse result = orderService.getOrderById(100L);

        assertSame(expected, result);
        verify(accessGuard).requireVenuePermission(100L, 200L, Permission.ORDER_READ);
    }

    @Test
    void refundOrderItem_staffFromAnotherVenue_throwsForbiddenBeforeMutatingItem() {
        UserPrincipal staff = new UserPrincipal(
                7L, Role.ROLE_STAFF, List.of(new AccessScope(100L, 999L, ScopedRole.CASHIER))
        );
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(10L);
        snapshot.setOrganizationId(100L);
        snapshot.setVenueId(200L);

        Order order = new Order();
        order.setId(100L);
        OrderItem item = new OrderItem();
        item.setId(1L);
        item.setEventSessionId(10L);
        item.setItemStatus(OrderItemStatus.ACTIVE);

        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderItemRepository.findWithOrderAndTicketByIdAndOrderId(1L, 100L)).thenReturn(Optional.of(item));
        when(accessGuard.currentPrincipal()).thenReturn(staff);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireVenuePermission(100L, 200L, Permission.ORDER_REFUND);

        assertThrows(ForbiddenException.class, () -> orderService.refundOrderItem(100L, 1L));
        assertEquals(OrderItemStatus.ACTIVE, item.getItemStatus());
        verify(orderRepository).findByIdForUpdate(100L);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchOrders_appliesAccessSpecificationAndMapsPage() {
        when(accessGuard.currentPrincipal()).thenReturn(new UserPrincipal(1L, Role.ROLE_ADMIN));
        Pageable pageable = PageRequest.of(0, 20);
        when(orderRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(Page.empty(pageable));

        orderService.searchOrders(null, pageable);

        verify(orderRepository).findAll(any(Specification.class), eq(pageable));
    }
}

