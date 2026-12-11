package dev.kostya.ticketplatform.infrastructure.repositories;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.infrastructure.integration.dto.VenueSyncDto;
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

public interface VenueRepository
        extends JpaRepository<Venue, Long>
        , JpaSpecificationExecutor<Venue> {

    @Query("""
        SELECT new dev.kostya.ticketplatform.infrastructure.integration.dto.VenueSyncDto(
                v.id,
                v.name,
                v.organizationId,
                v.city.id
        )
        FROM Venue v
        WHERE v.deletedAt IS NULL
        ORDER BY v.id
        """)
    Page<VenueSyncDto> findAllForSync(Pageable pageable);

    Optional<Venue> findByIdAndDeletedAtIsNull(Long id);

    boolean existsByOrganizationIdAndDeletedAtIsNull(Long organizationId);

    Page<EntityReference<Venue>> findByNameContainingIgnoreCaseAndDeletedAtIsNull(
            String name,
            Pageable pageable
    );

    @Query("""
        SELECT COUNT(v) > 0 FROM Venue v
        WHERE v.city.id = :cityId AND v.deletedAt IS NULL
        """)
    boolean existsByCityIdAndDeletedAtIsNull(@Param("cityId") Long cityId);

    @Query("""
    SELECT v.id FROM Venue v
    WHERE v.city.id = :cityId
        AND v.deletedAt IS NULL
    """)
    List<Long> findActiveIdsByCityId(@Param("cityId") Long cityId);

    @Query("""
    SELECT v.id FROM Venue v
    WHERE v.city.id = :cityId
        AND v.deletionOperationId = :opId
    """)
    List<Long> findIdsByCityIdAndDeletionOperationId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Venue v
    SET v.deletedAt = :now,
        v.deletionOperationId = :opId,
        v.updatedAt = :now
    WHERE v.city.id = :cityId
        AND v.deletedAt IS NULL
    """)
    int softDeleteActiveByCityId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Venue v
    SET v.deletedAt = NULL,
        v.deletionOperationId = NULL,
        v.updatedAt = :now
    WHERE v.city.id = :cityId
        AND v.deletionOperationId = :opId
    """)
    int restoreByCityIdAndOperationId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );
}
