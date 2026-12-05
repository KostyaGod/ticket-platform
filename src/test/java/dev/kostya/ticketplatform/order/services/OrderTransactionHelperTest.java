package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.payment.PaymentRequestedEvent;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.order.dto.response.OrderDetailsResponse;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.OrderItemStatus;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.events.OrderPaymentEventPublisher;
import dev.kostya.ticketplatform.order.mapper.OrderMapper;
import dev.kostya.ticketplatform.order.repositories.OrderRepository;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import dev.kostya.ticketplatform.order.repositories.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderTransactionHelperTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private SessionSnapshotRepository sessionSnapshotRepository;
    @Mock
    private OrderPaymentEventPublisher eventPublisher;
    @Mock
    private OrderMapper orderMapper;
    @Mock
    private AccessGuard accessGuard;

    @InjectMocks
    private OrderTransactionHelper helper;

    private OrderSessionSnapshot openSession;
    private Ticket ticket1;
    private Ticket ticket2;

    @BeforeEach
    void setUp() {
        Instant now = Instant.now();
        openSession = new OrderSessionSnapshot();
        openSession.setId(10L);
        openSession.setOrganizationId(1L);
        openSession.setVenueId(2L);
        openSession.setEventName("Symphony");
        openSession.setVenueName("Philharmonic");
        openSession.setHallName("Grand Hall");
        openSession.setScheduled(true);
        openSession.setSalesStartAt(now.minus(1, ChronoUnit.DAYS));
        openSession.setSalesEndAt(now.plus(1, ChronoUnit.DAYS));
        openSession.setStartAt(now.plus(2, ChronoUnit.DAYS));

        ticket1 = createTicket(100L, 10L, 1, 1, new BigDecimal("1000.00"), TicketStatus.AVAILABLE);
        ticket2 = createTicket(101L, 10L, 1, 2, new BigDecimal("1500.00"), TicketStatus.AVAILABLE);
    }

    @Test
    void createPendingOrder_success_reservesTicketsSavesOrderAndPublishesPaymentRequested() {
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllById(Set.of(100L, 101L))).thenReturn(List.of(ticket1, ticket2));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(555L);
            return o;
        });

        OrderDetailsResponse expected = new OrderDetailsResponse(
                555L, "ORD-TEST", 5L, null, new BigDecimal("2500.00"),
                BigDecimal.ZERO, OrderStatus.PENDING_PAYMENT, null, Instant.now(), List.of(), null
        );
        when(orderMapper.toDetails(any(Order.class))).thenReturn(expected);

        OrderDetailsResponse result = helper.createPendingOrder(
                10L, Set.of(100L, 101L), 5L, null, PaymentMethod.CARD, true
        );

        assertSame(expected, result);
        assertEquals(TicketStatus.RESERVED, ticket1.getTicketStatus());
        assertEquals(TicketStatus.RESERVED, ticket2.getTicketStatus());

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(orderCaptor.capture());
        Order savedOrder = orderCaptor.getValue();
        assertTrue(savedOrder.getOrderNumber().startsWith("ORD-"));
        assertEquals(OrderStatus.PENDING_PAYMENT, savedOrder.getOrderStatus());
        assertEquals(new BigDecimal("2500.00"), savedOrder.getTotalAmount());
        assertEquals(2, savedOrder.getItems().size());
        assertTrue(savedOrder.getItems().stream().allMatch(i -> i.getItemStatus() == OrderItemStatus.PENDING));

        ArgumentCaptor<PaymentRequestedEvent> eventCaptor = ArgumentCaptor.forClass(PaymentRequestedEvent.class);
        verify(eventPublisher).publishPaymentRequested(eventCaptor.capture());
        assertEquals(555L, eventCaptor.getValue().orderId());
        assertEquals(new BigDecimal("2500.00"), eventCaptor.getValue().amount());
        assertEquals(PaymentMethod.CARD, eventCaptor.getValue().paymentMethod());
        assertTrue(eventCaptor.getValue().simulateFailure());
    }

    @Test
    void createPendingOrder_salesClosed_throwsBadRequestException() {
        openSession.setScheduled(false);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));

        assertThrows(BadRequestException.class,
                () -> helper.createPendingOrder(10L, Set.of(100L), 5L, null, PaymentMethod.CARD, false));

        verifyNoInteractions(ticketRepository, orderRepository, eventPublisher);
    }

    @Test
    void createPendingOrder_missingTicket_throwsEntityNotFoundException() {
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllById(Set.of(100L, 999L))).thenReturn(List.of(ticket1));

        assertThrows(EntityNotFoundException.class,
                () -> helper.createPendingOrder(10L, Set.of(100L, 999L), 5L, null, PaymentMethod.CARD, false));
    }

    @Test
    void createPendingOrder_ticketFromAnotherSession_throwsBadRequestException() {
        ticket1.setEventSessionId(99L);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllById(Set.of(100L))).thenReturn(List.of(ticket1));

        assertThrows(BadRequestException.class,
                () -> helper.createPendingOrder(10L, Set.of(100L), 5L, null, PaymentMethod.CARD, false));
    }

    @Test
    void createPendingOrder_ticketNotAvailable_throwsConflictException() {
        ticket1.setTicketStatus(TicketStatus.RESERVED);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllById(Set.of(100L))).thenReturn(List.of(ticket1));

        assertThrows(ConflictException.class,
                () -> helper.createPendingOrder(10L, Set.of(100L), 5L, null, PaymentMethod.CARD, false));
    }

    @Test
    void createPendingOrder_cashierOnOwnVenue_checksVenuePermissionAndSaves() {
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllById(Set.of(100L))).thenReturn(List.of(ticket1));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(556L);
            return o;
        });

        helper.createPendingOrder(10L, Set.of(100L), 42L, 7L, PaymentMethod.CASH, false);

        verify(accessGuard).requireVenuePermission(1L, 2L, Permission.ORDER_SELL);
        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void createPendingOrder_cashierFromAnotherVenue_throwsForbiddenBeforeCreatingOrder() {
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireVenuePermission(1L, 2L, Permission.ORDER_SELL);

        assertThrows(ForbiddenException.class,
                () -> helper.createPendingOrder(10L, Set.of(100L), 42L, 7L, PaymentMethod.CASH, false));
        verifyNoInteractions(ticketRepository, orderRepository, eventPublisher);
    }

    private Ticket createTicket(Long id, Long sessionId, int row, int seat, BigDecimal price, TicketStatus status) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setEventSessionId(sessionId);
        ticket.setRowNumber(row);
        ticket.setSeatNumber(seat);
        ticket.setSeatType("STANDARD");
        ticket.setPrice(price);
        ticket.setTicketStatus(status);
        return ticket;
    }
}
