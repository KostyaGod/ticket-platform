package dev.kostya.ticketplatform.order.entity;

import dev.kostya.ticketplatform.common.entity.AbstractSyncEntity;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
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
public class OrderSessionSnapshot extends AbstractSyncEntity implements Persistable<Long> {

    @Id
    @Column(name = "session_id")
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "venue_id", nullable = false)
    private Long venueId;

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
        snapshot.setOrganizationId( dto.organizationId() );
        snapshot.setVenueId( dto.venueId() );
        snapshot.setEventName( dto.eventName() );
        snapshot.setVenueName( dto.venueName() );
        snapshot.setHallName( dto.hallName() );
        snapshot.setScheduled( dto.scheduled() );
        snapshot.setSalesStartAt( dto.salesStartAt() );
        snapshot.setSalesEndAt( dto.salesEndAt() );
        snapshot.setStartAt( dto.startAt() );
        snapshot.setSyncedAt( Instant.now() );
        return snapshot;
    }

    public void applyUpdate(EventSessionUpdatedEvent event) {
        this.organizationId = event.organizationId();
        this.venueId = event.venueId();
        this.eventName = event.eventName();
        this.venueName = event.venueName();
        this.hallName = event.hallName();
        this.scheduled = event.isOpenableForSales();
        this.salesStartAt = event.salesStartAt();
        this.salesEndAt = event.salesEndAt();
        this.startAt = event.startAt();
        this.syncedAt = event.occurredAt();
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
