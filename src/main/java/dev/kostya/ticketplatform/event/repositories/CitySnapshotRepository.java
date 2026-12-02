package dev.kostya.ticketplatform.event.repositories;

import dev.kostya.ticketplatform.event.entity.CitySnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface CitySnapshotRepository extends JpaRepository<CitySnapshot, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE CitySnapshot c
    SET c.deletedAt = :now,
        c.deletionOperationId = :opId,
        c.syncedAt = :now
    WHERE c.id = :id
        AND c.deletedAt IS NULL
        AND c.syncedAt <= :now
    """)
    int softDeleteById(
            @Param("id") Long id,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE CitySnapshot c
    SET c.deletedAt = NULL,
        c.deletionOperationId = NULL,
        c.syncedAt = :now
    WHERE c.id = :id
        AND c.deletedAt IS NOT NULL
        AND c.syncedAt <= :now
    """)
    int restoreById(
            @Param("id") Long id,
            @Param("now") Instant now
    );
}
