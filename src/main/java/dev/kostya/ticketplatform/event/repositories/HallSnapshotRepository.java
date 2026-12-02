package dev.kostya.ticketplatform.event.repositories;

import dev.kostya.ticketplatform.event.entity.HallSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface HallSnapshotRepository extends JpaRepository<HallSnapshot, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE HallSnapshot h
        SET h.deletedAt = :now,
            h.deletionOperationId = :opId,
            h.syncedAt = :now
        WHERE h.id = :id
          AND h.deletedAt IS NULL
          AND h.syncedAt <= :now
        """)
    int softDeleteById(
            @Param("id") Long id,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Query("""
        SELECT h FROM HallSnapshot h
        JOIN FETCH h.venue v
        JOIN FETCH v.city c
        WHERE h.id = :hallId
            AND h.deletedAt IS NULL
            AND v.deletedAt IS NULL
            AND c.deletedAt IS NULL
        """)
    Optional<HallSnapshot> findActiveWithHierarchy(@Param("hallId") Long hallId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE HallSnapshot h
        SET h.deletedAt = :now,
            h.deletionOperationId = :opId,
            h.syncedAt = :now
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
        UPDATE HallSnapshot h
        SET h.deletedAt = :now,
            h.deletionOperationId = :opId,
            h.syncedAt = :now
        WHERE h.venue.id IN (
            SELECT v.id FROM VenueSnapshot v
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
        UPDATE HallSnapshot h
        SET h.deletedAt = NULL,
            h.deletionOperationId = NULL,
            h.syncedAt = :now
        WHERE h.id = :id
          AND h.deletedAt IS NOT NULL
          AND h.syncedAt <= :now
        """)
    int restoreById(
            @Param("id") Long id,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE HallSnapshot h
        SET h.deletedAt = NULL,
            h.deletionOperationId = NULL,
            h.syncedAt = :now
        WHERE h.deletionOperationId = :opId
        """)
    int restoreByOperationId(
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );
}
