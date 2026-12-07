package dev.kostya.ticketplatform.event.repositories;

import dev.kostya.ticketplatform.event.entity.VenueSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface VenueSnapshotRepository extends JpaRepository<VenueSnapshot, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE VenueSnapshot v
        SET v.deletedAt = :now,
            v.deletionOperationId = :opId,
            v.syncedAt = :now
        WHERE v.id = :id
          AND v.deletedAt IS NULL
          AND v.syncedAt <= :now
        """)
    int softDeleteById(
            @Param("id") Long id,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE VenueSnapshot v
        SET v.deletedAt = :now,
            v.deletionOperationId = :opId,
            v.syncedAt = :now
        WHERE v.city.id = :cityId
            AND v.deletedAt IS NULL
        """)
    int softDeleteActiveByCityId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId,
            @Param("now")Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE VenueSnapshot v
        SET v.deletedAt = NULL,
            v.deletionOperationId = NULL,
            v.syncedAt = :now
        WHERE v.id = :id
          AND v.deletedAt IS NOT NULL
          AND v.syncedAt <= :now
        """)
    int restoreById(
            @Param("id") Long id,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE VenueSnapshot v
        SET v.deletedAt = NULL,
            v.deletionOperationId = NULL,
            v.syncedAt = :now
        WHERE v.deletionOperationId = :opId
        """)
    int restoreByOperationId(
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );
}
