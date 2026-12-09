package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.PaymentMethod;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.dto.request.CashierCheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.CheckoutRequest;
import dev.kostya.ticketplatform.order.dto.request.OrderFilter;
import dev.kostya.ticketplatform.order.dto.response.*;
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
import dev.kostya.ticketplatform.order.specifications.OrderSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {
    private final OrderTransactionHelper transactionHelper;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final SeatHoldRepository seatHoldRepository;
    private final OrderPaymentEventPublisher eventPublisher;
    private final OrderMapper orderMapper;
    private final SessionSnapshotRepository sessionSnapshotRepository;
    private final AccessGuard accessGuard;

    @Override
    public CheckoutAcceptedResponse checkout(
            Long sessionId,
            Long userId,
            CheckoutRequest request
    ) {
        if (request.paymentMethod() == PaymentMethod.CASH) {
            throw new BadRequestException("Cash payment is available only at the box office");
        }

        OrderDetailsResponse details = initiateCheckout(
                sessionId,
                request.ticketIds(),
                userId,
                userId,
                null,
                request.paymentMethod(),
                request.simulatePaymentFailure()
        );

        return orderMapper.toCheckoutAccepted( details );
    }

    @Transactional(readOnly = true)
    @Override
    public CheckoutStatusResponse getCheckoutStatus(Long orderOwnerId, String orderNumber) {
        Order order = orderRepository.findWithItemsByOrderNumberAndUserId( orderNumber, orderOwnerId )
                .orElseThrow(() -> new EntityNotFoundException("Order", orderNumber));

        List<TicketResponse> tickets = order.getItems().stream()
                .filter( i -> i.getItemStatus() != OrderItemStatus.PENDING
                        && i.getItemStatus() != OrderItemStatus.CANCELLED )
                .map(orderMapper::toClientTicket)
                .toList();

        return new CheckoutStatusResponse(
                order.getOrderNumber(),
                order.getTotalAmount(),
                order.getOrderStatus(),
                order.getFailureReason(),
                tickets
        );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<TicketResponse> getMyTickets(
            Long userId,
            ClientTicketFilter filter,
            Pageable pageable
    ) {
        ClientTicketFilter effective = filter != null ? filter : ClientTicketFilter.UPCOMING;
        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(
                        pageable.getPageNumber(),
                        pageable.getPageSize(),
                        effective == ClientTicketFilter.UPCOMING
                                ? Sort.by( Sort.Direction.ASC, "sessionStartAt" )
                                : Sort.by( Sort.Direction.DESC, "sessionStartAt" )
                );
        Instant now = Instant.now();

        Page<OrderItem> page = switch (effective) {
            case UPCOMING -> orderItemRepository.findUpcomingByUserId( userId, now, effectivePageable );
            case PAST -> orderItemRepository.findPastByUserId( userId, now, effectivePageable );
            case REFUNDED -> orderItemRepository.findByUserIdAndStatuses(
                    userId, List.of( OrderItemStatus.REFUNDED ), effectivePageable
            );
            case ALL -> orderItemRepository.findByUserIdAndStatuses(
                    userId,
                    List.of( OrderItemStatus.ACTIVE, OrderItemStatus.REFUND_PENDING, OrderItemStatus.REFUNDED ),
                    effectivePageable
            );
        };

        return new PageModel<>( page.map(orderMapper::toClientTicket) );
    }

    @Transactional(readOnly = true)
    @Override
    public TicketResponse getMyTicketById(Long userId, Long itemId) {
        OrderItem item = orderItemRepository.findByIdAndOrderUserId( itemId, userId )
                .filter( i -> i.getItemStatus() != OrderItemStatus.PENDING
                        && i.getItemStatus() != OrderItemStatus.CANCELLED )
                .orElseThrow( () -> new EntityNotFoundException( "Ticket", itemId ) );
        return orderMapper.toClientTicket( item );
    }

    @Transactional
    @Override
    public TicketResponse refundMyTicket(Long userId, Long itemId) {
        Long orderId = orderItemRepository.findOrderIdByIdAndUserId( itemId, userId )
                .orElseThrow(() -> new EntityNotFoundException( "Ticket", itemId ));
        orderRepository.findByIdForUpdate( orderId )
                .orElseThrow(() -> new EntityNotFoundException( "Order", orderId ));

        OrderItem item = orderItemRepository.findWithOrderAndTicketByIdAndUserId( itemId, userId )
                .orElseThrow(() -> new EntityNotFoundException( "Ticket", itemId ));

        if (!item.getSessionStartAt().isAfter( Instant.now() )) {
            throw new BadRequestException("Cannot refund a ticket after the session has started");
        }

        requestSingleItemRefund( item );
        return orderMapper.toClientTicket(item);
    }

    @Override
    public OrderDetailsResponse cashierCheckout(
            Long sessionId,
            Long cashierId,
            CashierCheckoutRequest request) {
        return initiateCheckout(
                sessionId,
                request.ticketIds(),
                cashierId,
                request.customerId(),
                cashierId,
                request.paymentMethod(),
                request.simulatePaymentFailure()
        );
    }

    @Transactional
    @Override
    public OrderDetailsResponse refundOrderItem(Long orderId, Long itemId) {
        orderRepository.findByIdForUpdate( orderId )
                .orElseThrow(() -> new EntityNotFoundException( "Order", orderId ));

        OrderItem item = orderItemRepository.findWithOrderAndTicketByIdAndOrderId( itemId, orderId )
                .orElseThrow(() -> new EntityNotFoundException( "OrderItem", itemId ));
        requireSessionPermission(item.getEventSessionId(), Permission.ORDER_REFUND);
        requestSingleItemRefund( item );

        Order updated = orderRepository.findWithItemsAndTicketsById( orderId )
                .orElseThrow(() -> new EntityNotFoundException( "Order", orderId ));
        return orderMapper.toDetails( updated );
    }

    @Transactional
    @Override
    public OrderDetailsResponse refundFullOrder(Long orderId) {
        orderRepository.findByIdForUpdate( orderId )
                .orElseThrow(() -> new EntityNotFoundException("Order", orderId));

        Order order = orderRepository.findWithItemsAndTicketsById( orderId )
                .orElseThrow(() -> new EntityNotFoundException("Order", orderId));
        requireOrderSessionPermission(order, Permission.ORDER_REFUND);
        validateOrderRefundable( order );

        List<OrderItem> activeItems = order.getItems().stream()
                .filter( i -> i.getItemStatus() == OrderItemStatus.ACTIVE )
                .toList();
        if (activeItems.isEmpty()) {
            throw new ConflictException("Order " + orderId + " has no active items to refund");
        }

        BigDecimal refundAmount = BigDecimal.ZERO;
        for (OrderItem item : activeItems) {
            item.setItemStatus( OrderItemStatus.REFUND_PENDING );
            refundAmount = refundAmount.add( item.getPrice() );
        }

        List<Long> itemIds = activeItems.stream()
                .map( OrderItem::getId )
                .toList();
        eventPublisher.publishRefundRequested(
                RefundRequestedEvent.of( order.getId(), itemIds, refundAmount )
        );

        return orderMapper.toDetails( order );
    }

    @Transactional(readOnly = true)
    @Override
    public PageModel<OrderSummaryResponse> searchOrders(OrderFilter filter, Pageable pageable) {
        UserPrincipal principal = accessGuard.currentPrincipal();
        Specification<Order> spec = Specification.allOf(
                OrderSpecification.build(filter),
                OrderSpecification.accessibleBy(principal, Permission.ORDER_READ)
        );
        Page<Order> page = orderRepository.findAll(spec, pageable);
        return new PageModel<>( page, orderMapper::toSummaryList );
    }

    @Transactional(readOnly = true)
    @Override
    public OrderDetailsResponse getOrderById(Long orderId) {
        Order order = orderRepository.findWithItemsAndTicketsById( orderId )
                .orElseThrow(() -> new EntityNotFoundException("Order", orderId));
        requireOrderSessionPermission(order, Permission.ORDER_READ);
        return orderMapper.toDetails( order );
    }

    private OrderDetailsResponse initiateCheckout(
            Long sessionId,
            Set<Long> ticketIds,
            Long holdOwnerId,
            Long orderUserId,
            Long orderCashierId,
            PaymentMethod paymentMethod,
            boolean simulateFailure
    ) {
        Optional<Long> notOwnedTicket = seatHoldRepository
                .findFirstNotOwnedByUser( sessionId, holdOwnerId, ticketIds );
        if (notOwnedTicket.isPresent()) {
            throw new ConflictException(
                    "Hold expired or does not belong to current user for ticket " + notOwnedTicket.get()
            );
        }

        return transactionHelper.createPendingOrder(
                sessionId,
                ticketIds,
                orderUserId,
                orderCashierId,
                paymentMethod,
                simulateFailure
        );
    }

    private void requireOrderSessionPermission(Order order, Permission permission) {
        if (accessGuard.currentPrincipal().hasGlobalAccess()) {
            return;
        }
        if (order.getItems().isEmpty()) {
            throw new ForbiddenException("Cannot verify venue ownership for empty order " + order.getId());
        }
        requireSessionPermission(order.getItems().getFirst().getEventSessionId(), permission);
    }

    private void requireSessionPermission(Long sessionId, Permission permission) {
        if (accessGuard.currentPrincipal().hasGlobalAccess()) {
            return;
        }
        OrderSessionSnapshot session = sessionSnapshotRepository.findById(sessionId)
                .orElseThrow(() -> new EntityNotFoundException("Session", sessionId));
        accessGuard.requireVenuePermission(
                session.getOrganizationId(),
                session.getVenueId(),
                permission
        );
    }

    private void requestSingleItemRefund(OrderItem item) {
        if (item.getItemStatus() != OrderItemStatus.ACTIVE) {
            throw new ConflictException(
                    "Cannot refund ticket " + item.getId() + " in state " + item.getItemStatus()
            );
        }

        Order order = item.getOrder();
        validateOrderRefundable( order );

        item.setItemStatus( OrderItemStatus.REFUND_PENDING );

        eventPublisher.publishRefundRequested(
                RefundRequestedEvent.of(
                        order.getId(),
                        List.of(item.getId()),
                        item.getPrice()
                )
        );
    }

    private void validateOrderRefundable(Order order) {
        if (order.getOrderStatus() != OrderStatus.PAID
                && order.getOrderStatus() != OrderStatus.PARTIALLY_REFUNDED) {
            throw new ConflictException(
                    "Order " + order.getId() + " cannot be refunded in state " + order.getOrderStatus()
            );
        }
    }
}
