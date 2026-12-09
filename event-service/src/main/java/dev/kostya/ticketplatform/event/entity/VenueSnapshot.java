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
@Table(name = "venue_snapshot")
@Getter @Setter
@NoArgsConstructor
public class VenueSnapshot extends AbstractSyncEntity implements Persistable<Long>, IdentifiableAndNamed, SoftDeletable {
    @Id
    @Column(name = "venue_id")
    private Long id;

    @Column(name = "venue_name", nullable = false)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private CitySnapshot city;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @OneToMany(mappedBy = "venue")
    private List<HallSnapshot> halls = new ArrayList<>();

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

    public VenueSnapshot(Long id, String name, CitySnapshot city, Long organizationId) {
        this.id = id;
        this.name = name;
        this.city = city;
        this.organizationId = organizationId;
    }

    public Long getCityId() {
        return city != null ? city.getId() : null;
    }

    public void addHall(HallSnapshot hall) {
        halls.add(hall);
        hall.setVenue(this);
    }

    public void removeHall(HallSnapshot hall) {
        halls.remove(hall);
        hall.setVenue(null);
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
