package dev.kostya.ticketplatform.event.repositories;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;
import dev.kostya.ticketplatform.event.dto.response.SessionDetailsResponse;
import dev.kostya.ticketplatform.event.dto.response.SessionShortResponse;
import dev.kostya.ticketplatform.event.entity.*;
import dev.kostya.ticketplatform.common.enums.EntityStatus;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventSessionRepository
        extends JpaRepository<EventSession, Long>,
        JpaSpecificationExecutor<EventSession> {

    interface NamedInfo {
        Long getId();
        String getName();

        default <T extends IdentifiableAndNamed> EntityReference<T> getReference() {
            return new EntityReference<T>(
                    getId(),
                    getName()
            );
        }
    }

    interface ShortProjection {
        Long getId();
        NamedInfo getVenue();
        Instant getStartAt();
    }

    default Page<SessionShortResponse> findAllShort(
            Specification<EventSession> spec,
            Pageable pageable
    ) {
        return findBy(
                spec,
                q -> q.as( ShortProjection.class )
                        .page( pageable )
        ).map( p -> new SessionShortResponse(
                p.getId(),
                p.getVenue().getReference(),
                p.getStartAt()
        ));
    }

    interface DetailsProjection {
        Long getId();
        NamedInfo getEvent();
        NamedInfo getHall();
        NamedInfo getVenue();
        NamedInfo getCity();
        Long getOrganizationId();
        EventSessionStatus getEventStatus();
        Instant getSalesStartAt();
        Instant getSalesEndAt();
        Instant getStartAt();
        Instant getEndAt();

        Instant getCreatedAt();
        Instant getUpdatedAt();
        Instant getDeletedAt();
        UUID getDeletionOperationId();
        EntityStatus getStatus();
    }

    default Page<SessionDetailsResponse> findAllDetails(
            Specification<EventSession> spec,
            Pageable pageable
    ) {
        return findBy(
                spec,
                q -> q.as( DetailsProjection.class )
                        .page( pageable )
        ).map( p -> new SessionDetailsResponse(
                p.getId(),
                p.getEvent().getReference(),
                p.getHall().getReference(),
                p.getVenue().getReference(),
                p.getCity().getReference(),
                p.getOrganizationId(),
                p.getEventStatus(),
                p.getSalesStartAt(),
                p.getSalesEndAt(),
                p.getStartAt(),
                p.getEndAt(),
                new EntityMetadata<>(
                        p.getCreatedAt(),
                        p.getUpdatedAt(),
                        p.getDeletedAt(),
                        p.getDeletionOperationId(),
                        p.getStatus()
                )
        ));
    }

    boolean existsByEventIdAndDeletedAtIsNull(Long eventId);

    @Query("""
        SELECT s FROM EventSession s
        JOIN FETCH s.event
        JOIN FETCH s.venue
        JOIN FETCH s.hall
        JOIN FETCH s.city
        WHERE s.id = :id
        """)
    Optional<EventSession> findByIdWithDetails(@Param("id") Long id);

    @Query("""
        SELECT COUNT(s) > 0
        FROM EventSession s
        WHERE s.hall.id = :hallId
          AND s.deletedAt IS NULL
          AND s.eventStatus <> dev.kostya.ticketplatform.common.enums.EventSessionStatus.CANCELLED
          AND s.startAt < :endAt
          AND s.endAt > :startAt
        """)
    boolean existsOverlappingSession(
            @Param("hallId") Long hallId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt
    );

    @Query("""
        SELECT COUNT(s) > 0
        FROM EventSession s
        WHERE s.hall.id = :hallId
          AND s.id <> :excludeId
          AND s.deletedAt IS NULL
          AND s.eventStatus <> dev.kostya.ticketplatform.common.enums.EventSessionStatus.CANCELLED
          AND s.startAt < :endAt
          AND s.endAt > :startAt
        """)
    boolean existsOverlappingSessionExcludingId(
            @Param("hallId") Long hallId,
            @Param("excludeId") Long excludeId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt
    );

    @Query("""
        SELECT s.startAt
        FROM EventSession s
        WHERE s.event.id = :eventId
          AND s.deletedAt IS NULL
          AND s.status = dev.kostya.ticketplatform.common.enums.EntityStatus.ACTIVE
          AND s.eventStatus = dev.kostya.ticketplatform.common.enums.EventSessionStatus.SCHEDULED
        ORDER BY s.startAt ASC
        """)
    List<Instant> findStartTimesByEventId(@Param("eventId") Long eventId);

    @Query("""
        SELECT s.startAt
        FROM EventSession s
        WHERE s.event.id = :eventId
          AND s.deletedAt IS NULL
          AND s.status = dev.kostya.ticketplatform.common.enums.EntityStatus.ACTIVE
          AND s.eventStatus = dev.kostya.ticketplatform.common.enums.EventSessionStatus.SCHEDULED
          AND s.startAt >= :from
        ORDER BY s.startAt ASC
        """)
    List<Instant> findStartTimesByEventIdAndStartAtFrom(
            @Param("eventId") Long eventId,
            @Param("from") Instant from
    );

    @Query("""
        SELECT s.startAt
        FROM EventSession s
        WHERE s.event.id = :eventId
          AND s.deletedAt IS NULL
          AND s.status = dev.kostya.ticketplatform.common.enums.EntityStatus.ACTIVE
          AND s.eventStatus = dev.kostya.ticketplatform.common.enums.EventSessionStatus.SCHEDULED
          AND s.startAt <= :to
        ORDER BY s.startAt ASC
        """)
    List<Instant> findStartTimesByEventIdAndStartAtTo(
            @Param("eventId") Long eventId,
            @Param("to") Instant to
    );

    @Query("""
        SELECT s.startAt
        FROM EventSession s
        WHERE s.event.id = :eventId
          AND s.deletedAt IS NULL
          AND s.status = dev.kostya.ticketplatform.common.enums.EntityStatus.ACTIVE
          AND s.eventStatus = dev.kostya.ticketplatform.common.enums.EventSessionStatus.SCHEDULED
          AND s.startAt BETWEEN :from AND :to
        ORDER BY s.startAt ASC
        """)
    List<Instant> findStartTimesByEventIdAndRange(
            @Param("eventId") Long eventId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query("""
        SELECT new dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto(
                s.id,
                s.organizationId,
                v.id,
                h.id,
                e.name,
                v.name,
                h.name,
                s.eventStatus,
                s.salesStartAt,
                s.salesEndAt,
                s.startAt
        )
        FROM EventSession s
        JOIN s.event e
        JOIN s.venue v
        JOIN s.hall h
        WHERE s.id = :id AND s.deletedAt IS NULL
        """)
    Optional<EventSessionSyncDto> findActiveWithDetailsById(
            @Param("id") Long id
    );

    @Query("""
        SELECT new dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto(
                s.id,
                s.organizationId,
                v.id,
                h.id,
                e.name,
                v.name,
                h.name,
                s.eventStatus,
                s.salesStartAt,
                s.salesEndAt,
                s.startAt
        )
        FROM EventSession s
        JOIN s.event e
        JOIN s.venue v
        JOIN s.hall h
        WHERE s.id IN :ids AND s.deletedAt IS NULL
        """)
    List<EventSessionSyncDto> findAllActiveWithDetailsByIdIn(
            @Param("ids") Collection<Long> ids
    );

    @Query("""
    SELECT s FROM EventSession s
    JOIN FETCH s.event
    JOIN FETCH s.venue
    JOIN FETCH s.hall
    WHERE s.deletedAt IS NULL AND s.city.id = :cityId
    """)
    List<EventSession> findAllActiveByCityIdWithDetails(@Param("cityId") Long cityId);

    @Query("""
    SELECT s FROM EventSession s
    JOIN FETCH s.event
    JOIN FETCH s.venue
    JOIN FETCH s.hall
    WHERE s.deletedAt IS NULL AND s.venue.id = :venueId
    """)
    List<EventSession> findAllActiveByVenueIdWithDetails(@Param("venueId") Long venueId);


    @Query("""
    SELECT s FROM EventSession s
    JOIN FETCH s.event
    JOIN FETCH s.venue
    JOIN FETCH s.hall
    WHERE s.deletedAt IS NULL AND s.event.id = :eventId
    """)
    List<EventSession> findAllActiveByEventIdWithDetails(@Param("eventId") Long eventId);

    @Query("""
    SELECT s FROM EventSession s
    JOIN FETCH s.event
    JOIN FETCH s.venue
    JOIN FETCH s.hall
    JOIN FETCH s.city
    WHERE s.deletionOperationId = :opId
    """)
    List<EventSession> findAllByDeletionOperationIdWithDetails(@Param("opId") UUID opId);

    @Query("""
    SELECT s FROM EventSession s
    JOIN FETCH s.event
    JOIN FETCH s.venue
    JOIN FETCH s.hall
    WHERE s.hall.id = :hallId AND s.deletedAt IS NULL
    """)
    List<EventSession> findAllActiveByHallIdWithDetails(@Param("hallId") Long hallId);

    @Query("""
    SELECT s FROM EventSession s
    JOIN FETCH s.event
    JOIN FETCH s.venue
    JOIN FETCH s.hall
    JOIN FETCH s.city
    WHERE s.hall.id = :hallId AND s.deletionOperationId = :opId
    """)
    List<EventSession> findAllByHallIdAndDeletionOperationIdWithDetails(
            @Param("hallId") Long hallId,
            @Param("opId") UUID opId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
    UPDATE event_sessions
    SET city_id = :cityId,
        organization_id = :organizationId,
        updated_at = now()
    WHERE venue_id = :venueId
    """, nativeQuery = true)
    int updateCityAndOrganizationByVenueId(
            @Param("venueId") Long venueId,
            @Param("cityId") Long cityId,
            @Param("organizationId") Long organizationId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
    UPDATE event_sessions
    SET venue_id = :venueId,
        city_id = :cityId,
        organization_id = :organizationId,
        updated_at = now()
    WHERE hall_id = :hallId
    """, nativeQuery = true)
    int updateLocationByHallId(
            @Param("hallId") Long hallId,
            @Param("venueId") Long venueId,
            @Param("cityId") Long cityId,
            @Param("organizationId") Long organizationId
    );
}
