package dev.kostya.ticketplatform.order.entity;

import dev.kostya.ticketplatform.order.integration.dto.SessionInfoDto;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

@Entity
@Table(name = "order_session_snapshots")
@Getter @Setter
@NoArgsConstructor
public class OrderSessionSnapshot implements Persistable<Long> {

    @Id
    @Column(name = "session_id")
    private Long id;

    @Column(name = "event_name", nullable = false)
    private String eventName;

    @Column(name = "venue_name", nullable = false)
    private String venueName;

    @Column(name = "hall_name", nullable = false)
    private String hallName;

    @Column(nullable = false)
    private boolean scheduled;

    @Column(name = "sales_start_at", nullable = false)
    private Instant salesStartAt;

    @Column(name = "sales_end_at", nullable = false)
    private Instant salesEndAt;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Transient
    private boolean isNew = true;

    public static OrderSessionSnapshot from(SessionInfoDto dto) {
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId( dto.sessionId() );
        snapshot.setEventName( dto.eventName() );
        snapshot.setVenueName( dto.venueName() );
        snapshot.setHallName( dto.hallName() );
        snapshot.setScheduled( dto.scheduled() );
        snapshot.setSalesStartAt( dto.salesStartAt() );
        snapshot.setSalesEndAt( dto.salesEndAt() );
        snapshot.setStartAt( dto.startAt() );
        return snapshot;
    }

    public boolean isSalesOpen(Instant now) {
        return scheduled
                && !now.isBefore(salesStartAt)
                && !now.isAfter(salesEndAt);
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }
}