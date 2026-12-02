package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderItem;
import dev.kostya.ticketplatform.order.enums.OrderItemStatus;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.repositories.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentCallbackService {
    private static final int MAX_FAILURE_REASON_LENGTH = 255;

    private final OrderRepository orderRepository;

    public record HoldReleaseDate(
            Long sessionId,
            Long holdOwnerId,
            List<Long> ticketIds
    ) {}

    /**
     * Финализирует оплаченный заказ: PENDING_PAYMENT -> PAID, билеты RESERVED -> SOLD.
     * Идемпотентен: при повторном событии для уже обработанного заказа возвращает Optional.empty().
     */
    @Transactional
    public Optional<HoldReleaseDate> handlePaymentSucceeded(Long orderId) {
        Order order = orderRepository.findById( orderId )
                .orElse(null);

        if (order == null) {
            log.warn("Received payment succeeded for unknown order {}", orderId);
            return Optional.empty();
        }

        if (order.getOrderStatus() != OrderStatus.PENDING_PAYMENT) {
            log.info("Ignoring payment succeeded for order {} already in status {}",
                    orderId, order.getOrderStatus());
            return Optional.empty();
        }

        order.setOrderStatus( OrderStatus.PAID );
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
                .map( i -> i.getTicket().getId())
                .toList();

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
        Order order = orderRepository.findWithItemsAndTicketsById( orderId )
                .orElse(null);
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

        BigDecimal totalRefunded = order.getRefundedAmount().add( newlyRefunded );
        order.setRefundedAmount( totalRefunded );
        order.setOrderStatus(
                totalRefunded.compareTo( order.getTotalAmount() ) == 0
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
        Order order = orderRepository.findWithItemsAndTicketsById( orderId )
                .orElse(null);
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
        Order order = orderRepository.findWithItemsAndTicketsById( orderId )
                .orElse(null);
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
        order.setFailureReason( truncate( failureReason ) );

        for (OrderItem item : order.getItems()) {
            item.setItemStatus( OrderItemStatus.CANCELLED );
            if (item.getTicket().getTicketStatus() == TicketStatus.RESERVED) {
                item.getTicket().setTicketStatus( TicketStatus.AVAILABLE );
            }
        }
    }

    private String truncate(String value) {
        if (value == null || value.length() <= MAX_FAILURE_REASON_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_FAILURE_REASON_LENGTH);
    }
}
