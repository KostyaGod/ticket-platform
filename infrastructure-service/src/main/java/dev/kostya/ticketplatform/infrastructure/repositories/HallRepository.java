package dev.kostya.ticketplatform.infrastructure.repositories;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.integration.dto.HallSyncDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HallRepository
        extends JpaRepository<Hall, Long>,
        JpaSpecificationExecutor<Hall> {

    @Query("""
        SELECT new dev.kostya.ticketplatform.infrastructure.integration.dto.HallSyncDto(
                h.id,
                h.name,
                h.venue.id
        )
        FROM Hall h
        WHERE h.deletedAt IS NULL
        ORDER BY h.id
        """)
    Page<HallSyncDto> findAllForSync(Pageable pageable);

    Optional<Hall> findByIdAndDeletedAtIsNull(Long id);

    Page<EntityReference<Hall>> findByNameContainingIgnoreCaseAndDeletedAtIsNull(
            String name,
            Pageable pageable
    );

    @Query("""
        SELECT COUNT(h) > 0 FROM Hall h
        WHERE h.venue.id = :venueId AND h.deletedAt IS NULL
        """)
    boolean existsByVenueIdAndDeletedAtIsNull(@Param("venueId") Long venueId);

    @Query("""
    SELECT h.id FROM Hall h
    WHERE h.venue.id IN (
            SELECT v.id FROM Venue v
            WHERE v.city.id = :cityId
        )
        AND h.deletedAt IS NULL
    """)
    List<Long> findActiveIdsByCityId(@Param("cityId") Long cityId);

    @Query("""
    SELECT h.id FROM Hall h
    WHERE h.venue.id = :venueId
        AND h.deletedAt IS NULL
    """)
    List<Long> findActiveIdsByVenueId(@Param("venueId") Long venueId);

    @Query("""
        SELECT h.id FROM Hall h
        WHERE h.venue.id IN (
                SELECT v.id FROM Venue v
                WHERE v.city.id = :cityId
            )
            AND h.deletionOperationId = :opId
        """)
    List<Long> findIdsByCityIdAndDeletionOperationId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId
    );

    @Query("""
        SELECT h.id FROM Hall h
        WHERE h.venue.id = :venueId
            AND h.deletionOperationId = :opId
        """)
    List<Long> findIdsByVenueIdAndDeletionOperationId(
            @Param("venueId") Long venueId,
            @Param("opId") UUID opId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Hall h
    SET h.deletedAt = :now,
        h.deletionOperationId = :opId,
        h.updatedAt = :now
    WHERE h.venue.id IN (
            SELECT v.id FROM Venue v
            WHERE v.city.id = :cityId
        )
        AND h.deletedAt IS NULL
    """)
    int softDeleteActiveByCityId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Hall h
    SET h.deletedAt = :now,
        h.deletionOperationId = :opId,
        h.updatedAt = :now
    WHERE h.venue.id = :venueId
        AND h.deletedAt IS NULL
    """)
    int softDeleteActiveByVenueId(
            @Param("venueId") Long venueId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Hall h
    SET h.deletedAt = NULL,
        h.deletionOperationId = NULL,
        h.updatedAt = :now
    WHERE h.deletionOperationId = :opId
    """)
    int restoreByOperationId(
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );
}
