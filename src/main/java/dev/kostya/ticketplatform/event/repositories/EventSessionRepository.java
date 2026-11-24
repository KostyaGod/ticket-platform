package dev.kostya.ticketplatform.event.repositories;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;
import dev.kostya.ticketplatform.event.dto.response.SessionDetailsResponse;
import dev.kostya.ticketplatform.event.dto.response.SessionShortResponse;
import dev.kostya.ticketplatform.event.entity.*;
import dev.kostya.ticketplatform.common.enums.EntityStatus;
import dev.kostya.ticketplatform.event.enums.EventSessionStatus;
import dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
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

    @Query("""
        SELECT s.startAt
        FROM EventSession s
        WHERE s.event.id = :eventId
          AND s.deletedAt IS null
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
}
