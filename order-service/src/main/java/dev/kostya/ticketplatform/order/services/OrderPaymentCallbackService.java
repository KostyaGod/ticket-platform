package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.events.order.OrderPaidEvent;
import dev.kostya.ticketplatform.common.events.payment.RefundRequestedEvent;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderItem;
import dev.kostya.ticketplatform.order.enums.OrderItemStatus;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.events.OrderLifecycleEventPublisher;
import dev.kostya.ticketplatform.order.events.OrderPaymentEventPublisher;
import dev.kostya.ticketplatform.order.repositories.OrderRepository;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.websocket.SeatMapBroadcaster;
import dev.kostya.ticketplatform.order.websocket.dto.SeatMapUpdateMessage;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentCallbackService {
    private static final int MAX_FAILURE_REASON_LENGTH = 255;

    private final SeatHoldRepository seatHoldRepository;
    private final SeatMapBroadcaster seatMapBroadcaster;
    private final OrderRepository orderRepository;
    private final OrderPaymentEventPublisher paymentEventPublisher;
    private final OrderLifecycleEventPublisher lifecycleEventPublisher;
    private final MeterRegistry meterRegistry;

    public record HoldReleaseDate(
            Long sessionId,
            Long holdOwnerId,
            List<Long> ticketIds
    ) {}

    /**
     * Финализирует оплаченный заказ: PENDING_PAYMENT -> PAID, билеты RESERVED -> SOLD.
     * Идемпотентен: при повторном событии для уже обработанного заказа возвращает Optional.empty().
     * Если заказ успел перейти в EXPIRED/FAILED до прихода подтверждения оплаты:
     * пытается восстановить билеты, если они всё ещё AVAILABLE, иначе запускает автоматический возврат.
     */
    @Transactional
    public Optional<HoldReleaseDate> handlePaymentSucceeded(Long orderId) {
        Order order = lockAndLoadOrder( orderId );

        if (order == null) {
            log.warn("Received payment succeeded for unknown order {}", orderId);
            return Optional.empty();
        }

        if (order.getOrderStatus() == OrderStatus.PAID
                || order.getOrderStatus() == OrderStatus.PARTIALLY_REFUNDED
                || order.getOrderStatus() == OrderStatus.REFUNDED) {
            log.info("Ignoring duplicate payment succeeded for order {} already in status {}",
                    orderId, order.getOrderStatus());
            return Optional.empty();
        }

        if (order.getOrderStatus() == OrderStatus.EXPIRED || order.getOrderStatus() == OrderStatus.FAILED) {
            boolean allAvailable = !order.getItems().isEmpty() && order.getItems().stream()
                    .allMatch( item -> item.getTicket().getTicketStatus() == TicketStatus.AVAILABLE );

            if (!allAvailable) {
                log.error("Late payment succeeded for {} order {} but one or more tickets are no longer available; initiating automatic refund of {}",
                        order.getOrderStatus(), orderId, order.getTotalAmount());
                paymentEventPublisher.publishRefundRequested(
                        RefundRequestedEvent.of( order.getId(), List.of(), order.getTotalAmount() )
                );
                return Optional.empty();
            }

            log.warn("Recovering {} order {} to PAID after late payment confirmation", order.getOrderStatus(), orderId);
        } else if (order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) {
            log.info("Ignoring payment succeeded for order {} in unexpected status {}",
                    orderId, order.getOrderStatus());
            return Optional.empty();
        }

        order.setOrderStatus( OrderStatus.PAID );
        String channel = order.getCashierId() != null ? "cashier" : "online";
        meterRegistry.counter("ticketplatform.orders.paid", "channel", channel).increment();
        order.setFailureReason( null );

        if (order.getItems().isEmpty()) {
            return Optional.empty();
        }

        for (OrderItem item : order.getItems()) {
            item.setItemStatus( OrderItemStatus.ACTIVE );
            item.getTicket().setTicketStatus( TicketStatus.SOLD );
        }

        Long holdOwnerId = order.getCashierId() != null
                ? order.getCashierId()
                : order.getUserId();
        Long sessionId = order.getItems().getFirst().getEventSessionId();
        List<Long> ticketIds = order.getItems().stream()
                .map( i -> i.getTicket().getId() )
                .toList();

        lifecycleEventPublisher.publishOrderPaid(
                OrderPaidEvent.of(
                        order.getId(),
                        sessionId,
                        order.getUserId(),
                        order.getCashierId()
                )
        );

        seatMapBroadcaster.broadcastStatus(
                sessionId,
                ticketIds,
                SeatMapItemStatus.SOLD,
                null
        );

        return Optional.of( new HoldReleaseDate( sessionId, holdOwnerId, ticketIds ) );
    }

    /**
     * Отменяет заказ при отказе оплаты: PENDING_PAYMENT -> FAILED, билеты RESERVED -> AVAILABLE.
     * Удержания в Redis при этом намеренно не удаляются, чтобы клиент мог оплатить другой картой.
     */
    @Transactional
    public void handlePaymentFailed(Long orderId, String failureReason) {
        cancelPendingOrder( orderId, OrderStatus.FAILED, failureReason );
    }

    /**
     * Переводит зависший неоплаченный заказ в EXPIRED и освобождает кресла (вызывается из OrderExpirationJob).
     */
    @Transactional
    public void expirePendingOrder(Long orderId) {
        cancelPendingOrder( orderId, OrderStatus.EXPIRED, "Payment timeout expired" );
    }

    /**
     * Подтверждает возврат: REFUND_PENDING -> REFUNDED, билеты SOLD -> AVAILABLE,
     * пересчитывает refundedAmount и статус заказа (PARTIALLY_REFUNDED / REFUNDED).
     */
    @Transactional
    public void handleRefundSucceeded(Long orderId, List<Long> orderItemIds) {
        Order order = lockAndLoadOrder( orderId );
        if (order == null) {
            log.warn("Received refund succeeded for unknown order {}", orderId);
            return;
        }

        Set<Long> targetIds = new HashSet<>( orderItemIds );
        List<OrderItem> pendingItems = order.getItems().stream()
                .filter( i -> targetIds.contains( i.getId() ) )
                .filter( i -> i.getItemStatus() == OrderItemStatus.REFUND_PENDING )
                .toList();

        if (pendingItems.isEmpty()) {
            log.info("Ignoring duplicate or already processed refund succeeded for order {}, items {}",
                    orderId, orderItemIds);
            return;
        }

        BigDecimal newlyRefunded = BigDecimal.ZERO;
        for (OrderItem item : pendingItems) {
            item.setItemStatus( OrderItemStatus.REFUNDED );
            item.getTicket().setTicketStatus( TicketStatus.AVAILABLE );
            newlyRefunded = newlyRefunded.add( item.getPrice() );
        }

        Long sessionId = pendingItems.getFirst().getEventSessionId();
        List<Long> refundedTicketIds = pendingItems.stream()
                .map(i -> i.getTicket().getId())
                .toList();
        seatMapBroadcaster.broadcastStatus(
                sessionId,
                refundedTicketIds,
                SeatMapItemStatus.AVAILABLE,
                null
        );

        BigDecimal currentRefunded = order.getRefundedAmount() != null
                ? order.getRefundedAmount()
                : BigDecimal.ZERO;
        BigDecimal totalRefunded = currentRefunded.add( newlyRefunded );
        order.setRefundedAmount( totalRefunded );
        order.setOrderStatus(
                totalRefunded.compareTo( order.getTotalAmount() ) >= 0
                        ? OrderStatus.REFUNDED
                        : OrderStatus.PARTIALLY_REFUNDED
        );
    }

    /**
     * Откатывает позиции при ошибке возврата в платёжном шлюзе: REFUND_PENDING -> ACTIVE.
     * Кресло остаётся SOLD за текущим владельцем.
     */
    @Transactional
    public void handleRefundFailed(Long orderId, List<Long> orderItemIds, String failureReason) {
        Order order = lockAndLoadOrder( orderId );
        if (order == null) {
            log.warn("Received refund failure for unknown order {}", orderId);
            return;
        }

        Set<Long> targetIds = new HashSet<>( orderItemIds );
        int reverted = 0;
        for (OrderItem item : order.getItems()) {
            if (targetIds.contains(item.getId())
                    && item.getItemStatus() == OrderItemStatus.REFUND_PENDING) {
                item.setItemStatus( OrderItemStatus.ACTIVE );
                reverted++;
            }
        }

        log.warn("Reverted {} REFUND_PENDING item(s) back to ACTIVE for order {}. Reason: {}",
                reverted, orderId, failureReason);
    }

    private void cancelPendingOrder(Long orderId, OrderStatus targetStatus, String failureReason) {
        Order order = lockAndLoadOrder( orderId );
        if (order == null) {
            log.warn("Received {} transition for unknown order {}", targetStatus, orderId);
            return;
        }

        if (order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) {
            log.info("Ignoring {} transition for order {} already in status {}",
                    targetStatus, orderId, order.getOrderStatus());
            return;
        }

        order.setOrderStatus( targetStatus );
        String reason = targetStatus == OrderStatus.EXPIRED ? "expired" : "payment_failed";
        meterRegistry.counter("ticketplatform.orders.failed", "reason", reason).increment();
        order.setFailureReason( truncate( failureReason ) );

        List<Long> releasedTicketIds = new ArrayList<>();
        for (OrderItem item : order.getItems()) {
            item.setItemStatus( OrderItemStatus.CANCELLED );
            if (item.getTicket().getTicketStatus() == TicketStatus.RESERVED) {
                item.getTicket().setTicketStatus( TicketStatus.AVAILABLE );
                releasedTicketIds.add( item.getTicket().getId() );
            }
        }
        if (!releasedTicketIds.isEmpty()) {
            Long sessionId = order.getItems().getFirst().getEventSessionId();
            Map<Long, Long> activeHoldOwners = seatHoldRepository.findHoldOwners(sessionId, releasedTicketIds);
            List<SeatMapUpdateMessage.SeatStatusChange> changes = releasedTicketIds.stream()
                    .map(ticketId -> {
                        Long holdOwnerId = activeHoldOwners.get( ticketId );
                        return holdOwnerId != null
                                ? new SeatMapUpdateMessage.SeatStatusChange(ticketId, SeatMapItemStatus.HELD, holdOwnerId)
                                : new SeatMapUpdateMessage.SeatStatusChange(ticketId, SeatMapItemStatus.AVAILABLE, null);
                    })
                    .toList();
            seatMapBroadcaster.broadcastChanges(sessionId, changes);
        }
    }

    private Order lockAndLoadOrder(Long orderId) {
        if (orderRepository.findByIdForUpdate( orderId ).isEmpty()) {
            return null;
        }
        return orderRepository.findWithItemsAndTicketsById( orderId ).orElse( null );
    }

    private String truncate(String value) {
        if (value == null || value.length() <= MAX_FAILURE_REASON_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_FAILURE_REASON_LENGTH);
    }
}
