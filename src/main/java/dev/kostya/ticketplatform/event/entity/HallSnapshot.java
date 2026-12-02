package dev.kostya.ticketplatform.event.entity;

import dev.kostya.ticketplatform.common.entity.AbstractSyncEntity;
import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;
import dev.kostya.ticketplatform.common.entity.SoftDeletable;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hall_snapshot")
@Getter @Setter
@NoArgsConstructor
public class HallSnapshot extends AbstractSyncEntity implements Persistable<Long>, IdentifiableAndNamed, SoftDeletable {
    @Id
    @Column(name = "hall_id")
    private Long id;

    @Column(name = "hall_name", nullable = false)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private VenueSnapshot venue;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deletion_operation_id")
    private UUID deletionOperationId;

    @Transient
    private boolean isNew = true;

    public HallSnapshot(Long id, String name, VenueSnapshot venue) {
        this.id = id;
        this.name = name;
        this.venue = venue;
    }

    public Long getVenueId() {
        return venue.getId();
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

    @Override
    public boolean isDeleted() {
        return this.deletedAt != null;
    }

    @Override
    public void markDeleted(UUID operationId) {
        this.deletedAt = Instant.now();
        this.deletionOperationId = operationId;
    }

    @Override
    public UUID markDeleted() {
        UUID operationId = UUID.randomUUID();
        markDeleted(operationId);
        return operationId;
    }

    @Override
    public UUID restore() {
        UUID operationId = this.deletionOperationId;
        this.deletedAt = null;
        this.deletionOperationId = null;
        return operationId;
    }
}
