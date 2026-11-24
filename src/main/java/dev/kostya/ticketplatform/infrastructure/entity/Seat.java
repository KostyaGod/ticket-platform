package dev.kostya.ticketplatform.infrastructure.entity;

import dev.kostya.ticketplatform.common.entity.SoftDeletableEntity;
import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;

import dev.kostya.ticketplatform.infrastructure.enums.SeatType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "seats",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_seats_hall_row_number",
                        columnNames = {"hall_id", "row_number", "seat_number"}
                )
        }
)
@Getter @Setter
@NoArgsConstructor
public class Seat extends SoftDeletableEntity implements IdentifiableAndNamed {
    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "seat_seq"
    )
    @SequenceGenerator(
            name = "seat_seq",
            sequenceName = "seat_seq",
            allocationSize = 50
    )
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hall_id", nullable = false)
    private Hall hall;

    @Column(name = "row_number", nullable = false)
    private Integer rowNumber;

    @Column(name = "seat_number", nullable = false)
    private Integer seatNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "seat_type", nullable = false, length = 32)
    private SeatType seatType = SeatType.STANDARD;

    public Long getHallId() {
        return hall.getId();
    }

    public String getName() {
        return rowNumber + "-" + seatNumber;
    }
}
