package dev.kostya.ticketplatform.order.entity;

import dev.kostya.ticketplatform.common.entity.BaseAuditEntity;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@NoArgsConstructor
@Getter @Setter
@Entity
@Table(
        name = "tickets",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_tickets_session_seat",
                columnNames = {"event_session_id", "seat_id"}
        )
)
public class Ticket extends BaseAuditEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ticket_seq")
    @SequenceGenerator(
            name = "ticket_seq",
            sequenceName = "ticket_seq",
            allocationSize = 50
    )
    private Long id;

    @Column(name = "event_session_id", nullable = false)
    private Long eventSessionId;

    @Column(name = "seat_id", nullable = false)
    private Long seatId;

    @Column(name = "row_number", nullable = false)
    private Integer rowNumber;

    @Column(name = "seat_number", nullable = false)
    private Integer seatNumber;

    @Column(name = "seat_type", nullable = false, length = 32)
    private String seatType;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(name = "ticket_status", nullable = false, length = 32)
    private TicketStatus ticketStatus;

    @Version
    @Column(nullable = false)
    private Long version;
}
