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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "city_snapshot")
@Getter @Setter
@NoArgsConstructor
public class CitySnapshot extends AbstractSyncEntity implements Persistable<Long>, IdentifiableAndNamed, SoftDeletable {

    @Id
    @Column(name = "city_id")
    private Long id;

    @Column(name = "city_name", nullable = false)
    private String name;

    @OneToMany(mappedBy = "city")
    private List<VenueSnapshot> venues = new ArrayList<>();

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deletion_operation_id")
    private UUID deletionOperationId;

    @Transient
    private boolean isNew = true;

    @Override
    public boolean isNew() {
        return isNew;
    }

    public CitySnapshot(Long id, String name) {
        this.id = id;
        this.name = name;
    }

    public void addVenue(VenueSnapshot venue) {
        venues.add(venue);
        venue.setCity(this);
    }

    public void removeVenue(VenueSnapshot venue) {
        venues.remove(venue);
        venue.setCity(null);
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
