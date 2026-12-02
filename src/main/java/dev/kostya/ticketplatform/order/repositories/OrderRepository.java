package dev.kostya.ticketplatform.order.repositories;

import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.enums.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository
        extends JpaRepository<Order, Long>,
        JpaSpecificationExecutor<Order> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        SELECT o FROM Order o
        LEFT JOIN FETCH o.items i
        LEFT JOIN FETCH i.ticket
        WHERE o.id = :id
        """)
    Optional<Order> findWithItemsAndTicketsById(@Param("id") Long id);

    @Query("""
        SELECT o FROM Order o
        LEFT JOIN FETCH o.items
        WHERE o.orderNumber = :orderNumber AND o.userId = :userId
        """)
    Optional<Order> findWithItemsByOrderNumberAndUserId(
            @Param("orderNumber") String orderNumber,
            @Param("userId") Long userId
    );

    @Query("""
        SELECT o FROM Order o
        LEFT JOIN FETCH o.items i
        WHERE o.id = :id AND o.userId = :userId
        """)
    Optional<Order> findWithItemsByIdAndUserId(
            @Param("id") Long id,
            @Param("userId") Long userId
    );

    Page<Order> findAllByUserId(Long userId, Pageable pageable);

    /**
     * Загружает только ID просроченных заказов (использует частичный индекс idx_orders_pending_expires).
     * Каждый заказ затем обрабатывается в отдельной транзакции, чтобы сбой одного не откатил остальные.
     */
    @Query("""
        SELECT o.id FROM Order o
        WHERE o.orderStatus = :status
            AND o.expiresAt < :now
        ORDER BY o.expiresAt ASC
        """)
    List<Long> findExpiredOrdersIds(
            @Param("status") OrderStatus status,
            @Param("now") Instant now,
            Pageable pageable
    );
}
