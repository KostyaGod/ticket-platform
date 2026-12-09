package dev.kostya.ticketplatform.order.repositories;

import dev.kostya.ticketplatform.order.entity.OrderItem;
import dev.kostya.ticketplatform.order.enums.OrderItemStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @Query("""
        SELECT oi FROM OrderItem oi
        JOIN FETCH oi.order
        JOIN FETCH oi.ticket
        WHERE oi.id = :itemId AND oi.order.id = :orderId
        """)
    Optional<OrderItem> findWithOrderAndTicketByIdAndOrderId(
            @Param("itemId") Long itemId,
            @Param("orderId") Long orderId
    );

    @Query("""
            SELECT oi FROM OrderItem oi
            JOIN FETCH oi.order
            JOIN FETCH oi.ticket
            WHERE oi.id = :itemId AND oi.order.userId = :userId
            """)
    Optional<OrderItem> findWithOrderAndTicketByIdAndUserId(
            @Param("itemId") Long itemId,
            @Param("userId") Long userId
    );

    @Query("""
        SELECT oi FROM OrderItem oi
        WHERE oi.id = :itemId AND oi.order.userId = :userId
        """)
    Optional<OrderItem> findByIdAndOrderUserId(
            @Param("itemId") Long itemId,
            @Param("userId") Long userId
    );

    @Query("""
        SELECT oi.order.id FROM OrderItem oi
        WHERE oi.id = :itemId AND oi.order.userId = :userId
        """)
    Optional<Long> findOrderIdByIdAndUserId(
            @Param("itemId") Long itemId,
            @Param("userId") Long userId
    );

    Optional<OrderItem> findByTicketCode(UUID ticketCode);

    List<OrderItem> findAllByTicketCodeIn(Collection<UUID> ticketCodes);

    /**
     * Для вкладки «Мои активные QR-билеты» в JavaFX UI.
     */
    @Query("""
        SELECT oi FROM OrderItem oi
        WHERE oi.order.userId = :userId
          AND oi.itemStatus IN ('ACTIVE', 'REFUND_PENDING')
          AND oi.sessionStartAt >= :now
        """)
    Page<OrderItem> findUpcomingByUserId(
            @Param("userId") Long userId,
            @Param("now") Instant now,
            Pageable pageable
    );

    /**
     * Для вкладки «Мои прошедшие QR-билеты» в JavaFX UI.
     */
    @Query("""
        SELECT oi FROM OrderItem oi
        WHERE oi.order.userId = :userId
          AND oi.itemStatus = 'ACTIVE'
          AND oi.sessionStartAt < :now
        """)
    Page<OrderItem> findPastByUserId(
            @Param("userId") Long userId,
            @Param("now") Instant now,
            Pageable pageable
    );

    /**
     * Для вкладки «Мои все|возвраты QR-билеты» в JavaFX UI.
     */
    @Query("""
        SELECT oi FROM OrderItem oi
        WHERE oi.order.userId = :userId
          AND oi.itemStatus IN :statuses
        """)
    Page<OrderItem> findByUserIdAndStatuses(
            @Param("userId") Long userId,
            @Param("statuses") Collection<OrderItemStatus> statuses,
            Pageable pageable
    );
}
