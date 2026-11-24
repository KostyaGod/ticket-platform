package dev.kostya.ticketplatform.order.entity;

import dev.kostya.ticketplatform.common.entity.BaseAuditEntity;
import dev.kostya.ticketplatform.order.enums.SeatType;
import dev.kostya.ticketplatform.order.enums.OrderItemStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@NoArgsConstructor
@Getter @Setter
@Entity
@Table(name = "order_items")
public class OrderItem extends BaseAuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "order_item_seq")
    @SequenceGenerator(
            name = "order_item_seq",
            sequenceName = "order_item_seq",
            allocationSize = 50
    )
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @Column(name = "ticket_code", nullable = false, unique = true)
    private UUID ticketCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_status", nullable = false, length = 32)
    private OrderItemStatus itemStatus = OrderItemStatus.PENDING;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "event_session_id", nullable = false)
    private Long eventSessionId;

    @Column(name = "event_name", nullable = false)
    private String eventName;

    @Column(name = "venue_name", nullable = false)
    private String venueName;

    @Column(name = "hall_name", nullable = false)
    private String hallName;

    @Column(name = "session_start_at", nullable = false)
    private Instant sessionStartAt;

    @Column(name = "row_number", nullable = false)
    private Integer rowNumber;

    @Column(name = "seat_number", nullable = false)
    private Integer seatNumber;

    @Column(name = "seat_type", nullable = false, length = 32)
    private String seatType;

    @PrePersist
    protected void onOrderItemCreate() {
        if (this.ticketCode == null) {
            this.ticketCode = UUID.randomUUID();
        }
    }
}
