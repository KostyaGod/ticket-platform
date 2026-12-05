package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.events.payment.PaymentRequestedEvent;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.order.dto.response.OrderDetailsResponse;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderItem;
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
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class OrderTransactionHelper {
    private static final Duration PAYMENT_EXPIRATION_WINDOW = Duration.ofMinutes(5);
    private static final DateTimeFormatter ORDER_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final OrderRepository orderRepository;
    private final TicketRepository ticketRepository;
    private final SessionSnapshotRepository sessionSnapshotRepository;
    private final OrderPaymentEventPublisher eventPublisher;
    private final OrderMapper orderMapper;
    private final AccessGuard accessGuard;

    /**
     * Резервирует билеты (AVAILABLE -> RESERVED), сохраняет Order(PENDING_PAYMENT)
     * и регистрирует PaymentRequestedEvent (уйдёт в payment AFTER_COMMIT).
     */
    @Transactional
    public OrderDetailsResponse createPendingOrder(
            Long sessionId,
            Set<Long> ticketIds,
            Long userId,
            Long cashierId,
            PaymentMethod paymentMethod,
            boolean simulateFailure
    ) {
        Instant now = Instant.now();

        OrderSessionSnapshot session = sessionSnapshotRepository.findById( sessionId )
                .orElseThrow(() -> new EntityNotFoundException("Tickets for session", sessionId));
        if (cashierId != null) {
            accessGuard.requireVenuePermission(
                    session.getOrganizationId(),
                    session.getVenueId(),
                    Permission.ORDER_SELL
            );
        }

        if (!session.isSalesOpen( now )) {
            throw new BadRequestException("Sales are not open for session " + sessionId);
        }

        List<Ticket> tickets = ticketRepository.findAllById( ticketIds );
        if (tickets.size() != ticketIds.size()) {
            throw new EntityNotFoundException("One or more requested tickets were not found");
        }

        Order order = new Order();
        order.setOrderNumber( generateOrderNumber( now ) );
        order.setUserId( userId );
        order.setCashierId( cashierId );
        order.setOrderStatus( OrderStatus.PENDING_PAYMENT );
        order.setExpiresAt( now.plus( PAYMENT_EXPIRATION_WINDOW ) );

        BigDecimal totalAmount = BigDecimal.ZERO;

        for (Ticket ticket : tickets) {
            if (!ticket.getEventSessionId().equals(sessionId)) {
                throw new BadRequestException(
                        "Ticket " + ticket.getId() + " does not belong to session " + sessionId
                );
            }

            if (ticket.getTicketStatus() != TicketStatus.AVAILABLE) {
                throw new ConflictException(
                        "Ticket " + ticket.getId() + " is not available (status: " + ticket.getTicketStatus() + ")"
                );
            }

            ticket.setTicketStatus( TicketStatus.RESERVED );
            totalAmount = totalAmount.add( ticket.getPrice() );

            OrderItem item = createItemFromSessionAndTicket( sessionId, ticket, session );
            order.addItem( item );
        }

        order.setTotalAmount( totalAmount );
        Order saved = orderRepository.save( order );

        eventPublisher.publishPaymentRequested(
                PaymentRequestedEvent.of(
                        saved.getId(),
                        saved.getOrderNumber(),
                        saved.getTotalAmount(),
                        paymentMethod,
                        simulateFailure
                )
        );

        return orderMapper.toDetails( saved );
    }

    private static OrderItem createItemFromSessionAndTicket(
            Long sessionId,
            Ticket ticket,
            OrderSessionSnapshot session
    ) {
        OrderItem item = new OrderItem();

        item.setTicket( ticket );
        item.setItemStatus( OrderItemStatus.PENDING );
        item.setPrice( ticket.getPrice() );
        item.setEventSessionId( sessionId );
        item.setEventName( session.getEventName() );
        item.setVenueName( session.getVenueName() );
        item.setHallName( session.getHallName() );
        item.setSessionStartAt( session.getStartAt() );
        item.setRowNumber( ticket.getRowNumber() );
        item.setSeatNumber( ticket.getSeatNumber() );
        item.setSeatType( ticket.getSeatType() );

        return item;
    }

    private String generateOrderNumber(Instant now) {
        String datePart = ORDER_DATE_FORMAT.format( now );
        String randomPart = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return "ORD-" + datePart + "-" + randomPart;
    }
}
