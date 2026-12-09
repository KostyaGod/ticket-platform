package dev.kostya.ticketplatform.event.services;

import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.event.entity.CitySnapshot;
import dev.kostya.ticketplatform.event.entity.EventSession;
import dev.kostya.ticketplatform.event.entity.HallSnapshot;
import dev.kostya.ticketplatform.event.entity.VenueSnapshot;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.events.EventSessionEventPublisher;
import dev.kostya.ticketplatform.event.mapper.SyncMapper;
import dev.kostya.ticketplatform.event.repositories.CitySnapshotRepository;
import dev.kostya.ticketplatform.event.repositories.EventSessionRepository;
import dev.kostya.ticketplatform.event.repositories.HallSnapshotRepository;
import dev.kostya.ticketplatform.event.repositories.VenueSnapshotRepository;
import dev.kostya.ticketplatform.event.integration.dto.CitySnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.HallSnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.VenueSnapshotDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class InfrastructureSnapshotServiceImpl implements InfrastructureSnapshotService {
    private final CitySnapshotRepository cityRepository;
    private final VenueSnapshotRepository venueRepository;
    private final HallSnapshotRepository hallRepository;
    private final EventSessionRepository eventSessionRepository;
    private final EventSessionEventPublisher sessionEventPublisher;
    private final SyncMapper syncMapper;

    @PersistenceContext
    private final EntityManager entityManager;
    private final JdbcTemplate jdbcTemplate;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public void upsertCitySnapshot(CitySyncedEvent event) {
        CitySnapshot city = cityRepository.findById( event.cityId() )
                .orElse(null);
        if (city != null && city.getSyncedAt() != null
                && event.occurredAt().isBefore( city.getSyncedAt() )) {
            return;
        }

        if (city == null) {
            city = new CitySnapshot( event.cityId(), event.name() );
        } else {
            city.setName( event.name() );
        }
        city.setSyncedAt( event.occurredAt() );
        cityRepository.save( city );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public void upsertVenueSnapshot(VenueSyncedEvent event) {
        VenueSnapshot venue = venueRepository.findById( event.venueId() )
                .orElse(null);
        if (venue != null && venue.getSyncedAt() != null
                && event.occurredAt().isBefore( venue.getSyncedAt() )) {
            return;
        }

        boolean nameChanged = venue != null
                && !Objects.equals( venue.getName(), event.name() );
        boolean cityChanged = venue != null
                && !Objects.equals( venue.getCityId(), event.cityId() );
        boolean orgChanged = venue != null
                && !Objects.equals( venue.getOrganizationId(), event.organizationId() );
        CitySnapshot cityRef = entityManager
                .getReference( CitySnapshot.class, event.cityId() );

        if (venue == null) {
            venue = new VenueSnapshot( event.venueId(), event.name(), cityRef, event.organizationId() );
        } else {
            venue.setName( event.name() );
            venue.setCity( cityRef );
            venue.setOrganizationId( event.organizationId() );
        }
        venue.setSyncedAt( event.occurredAt() );
        venueRepository.save( venue );

        if (cityChanged || orgChanged) {
            eventSessionRepository.updateCityAndOrganizationByVenueId(
                    event.venueId(),
                    event.cityId(),
                    event.organizationId()
            );
        }

        if (nameChanged || orgChanged) {
            eventSessionRepository.findAllActiveByVenueIdWithDetails( event.venueId() )
                    .forEach(this::publishSessionEvent);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public void upsertHallSnapshot(HallSyncedEvent event) {
        HallSnapshot hall = hallRepository.findById( event.hallId() )
                .orElse(null);
        if (hall != null && hall.getSyncedAt() != null
                && event.occurredAt().isBefore( hall.getSyncedAt() )) {
            return;
        }

        boolean nameChanged = hall != null
                && !Objects.equals( hall.getName(), event.name() );
        boolean venueChanged = hall != null
                && hall.getVenue() != null
                && !Objects.equals( hall.getVenue().getId(), event.venueId() );
        VenueSnapshot venueRef = entityManager
                .getReference( VenueSnapshot.class, event.venueId() );

        if (hall == null) {
            hall = new HallSnapshot( event.hallId(), event.name(), venueRef );
        } else {
            hall.setName( event.name() );
            hall.setVenue( venueRef );
        }
        hall.setSyncedAt( event.occurredAt() );
        hallRepository.save( hall );

        if (venueChanged) {
            venueRepository.findById( event.venueId() )
                    .filter(targetVenue -> targetVenue.getCityId() != null)
                    .ifPresent(targetVenue ->
                            eventSessionRepository.updateLocationByHallId(
                                    event.hallId(),
                                    targetVenue.getId(),
                                    targetVenue.getCityId(),
                                    targetVenue.getOrganizationId()
                            )
                    );
        }

        if (nameChanged || venueChanged) {
            eventSessionRepository.findAllActiveByHallIdWithDetails( event.hallId() )
                    .forEach(this::publishSessionEvent);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public void handleEntityDeleted(InfrastructureEntityDeletedEvent event) {
        UUID opId = event.deletionOperationId();
        Instant occurredAt = event.occurredAt();

        switch (event.entityType()) {
            case CITY -> cityRepository.softDeleteById( event.entityId(), opId, occurredAt );
            case VENUE -> venueRepository.softDeleteById( event.entityId(), opId, occurredAt );
            case HALL -> {
                hallRepository.softDeleteById( event.entityId(), opId, occurredAt );
                List<EventSession> activeSessions =
                        eventSessionRepository.findAllActiveByHallIdWithDetails(event.entityId());

                for (EventSession session : activeSessions) {
                    session.markDeleted(opId);
                    publishSessionEvent(session);
                }
            }
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Override
    public void handleEntityRestored(InfrastructureEntityRestoredEvent event) {
        UUID opId = event.deletionOperationId();
        Instant occurredAt = event.occurredAt();

        switch (event.entityType()) {
            case CITY -> cityRepository.restoreById( event.entityId(), occurredAt );
            case VENUE -> venueRepository.restoreById( event.entityId(), occurredAt );
            case HALL -> {
                hallRepository.restoreById( event.entityId(), occurredAt );
                if (opId == null) {
                    return;
                }

                List<EventSession> sessions = eventSessionRepository
                        .findAllByHallIdAndDeletionOperationIdWithDetails(event.entityId(), opId);

                for (EventSession session : sessions) {
                    if (session.getEvent().isDeleted()
                            || session.getVenue().isDeleted()
                            || session.getCity().isDeleted()) {
                        continue;
                    }
                    if (session.getEventStatus() != EventSessionStatus.CANCELLED
                            && eventSessionRepository.existsOverlappingSessionExcludingId(
                                    session.getHall().getId(),
                                    session.getId(),
                                    session.getStartAt(),
                                    session.getEndAt()
                            )) {
                        log.warn("Skipping restore of session {} for hall {}: hall already has an overlapping session",
                                session.getId(), event.entityId());
                        continue;
                    }
                    session.restore();
                    publishSessionEvent(session);
                }
            }
        }
    }

    private void publishSessionEvent(EventSession s) {
        sessionEventPublisher.publishSessionUpdated(
                EventSessionUpdatedEvent.of(
                        s.getId(),
                        s.getOrganizationId(),
                        s.getVenue().getId(),
                        s.getEvent().getName(),
                        s.getVenue().getName(),
                        s.getHall().getName(),
                        s.getEventStatus(),
                        s.isDeleted(),
                        s.getSalesStartAt(),
                        s.getSalesEndAt(),
                        s.getStartAt()
                )
        );
    }

    @Override
    public void saveAllCitiesByDto(List<CitySnapshotDto> cities) {
        if (cities.isEmpty()) return;

        Timestamp now = Timestamp.from(Instant.now());

        jdbcTemplate.batchUpdate("""
                INSERT INTO city_snapshot (city_id, city_name, deleted_at, deletion_operation_id, synced_at)
                VALUES (?, ?, NULL, NULL, ?)
                ON CONFLICT (city_id) DO UPDATE SET
                    city_name = EXCLUDED.city_name,
                    synced_at = EXCLUDED.synced_at
                WHERE city_snapshot.synced_at <= EXCLUDED.synced_at
                """,
                cities,
                500,
                (ps, dto) -> {
                    ps.setLong(1, dto.id());
                    ps.setString(2, dto.name());
                    ps.setTimestamp(3, now);
                }
        );
    }

    @Override
    public void saveAllVenuesByDto(List<VenueSnapshotDto> venues) {
        if (venues.isEmpty()) return;
        Timestamp now = Timestamp.from(Instant.now());

        jdbcTemplate.batchUpdate("""
                INSERT INTO venue_snapshot (venue_id, city_id, venue_name, organization_id, deleted_at, deletion_operation_id, synced_at)
                VALUES (?, ?, ?, ?, NULL, NULL, ?)
                ON CONFLICT (venue_id) DO UPDATE SET
                    city_id = EXCLUDED.city_id,
                    organization_id = EXCLUDED.organization_id,
                    venue_name = EXCLUDED.venue_name,
                    synced_at = EXCLUDED.synced_at
                WHERE venue_snapshot.synced_at <= EXCLUDED.synced_at
                """,
                venues,
                500,
                (ps, dto) -> {
                    ps.setLong(1, dto.id());
                    ps.setLong(2, dto.cityId());
                    ps.setString(3, dto.name());
                    ps.setLong(4, dto.organizationId());
                    ps.setTimestamp(5, now);
                }
        );
    }

    @Override
    public void saveAllHallsByDto(List<HallSnapshotDto> halls) {
        if (halls.isEmpty()) return;
        Timestamp now = Timestamp.from(Instant.now());

        jdbcTemplate.batchUpdate("""
                INSERT INTO hall_snapshot (hall_id, venue_id, hall_name, deleted_at, deletion_operation_id, synced_at)
                VALUES (?, ?, ?, NULL, NULL, ?)
                ON CONFLICT (hall_id) DO UPDATE SET
                    venue_id = EXCLUDED.venue_id,
                    hall_name = EXCLUDED.hall_name,
                    synced_at = EXCLUDED.synced_at
                WHERE hall_snapshot.synced_at <= EXCLUDED.synced_at
                """,
                halls,
                500,
                (ps, dto) -> {
                    ps.setLong(1, dto.id());
                    ps.setLong(2, dto.venueId());
                    ps.setString(3, dto.name());
                    ps.setTimestamp(4, now);
                }
        );
    }
}
