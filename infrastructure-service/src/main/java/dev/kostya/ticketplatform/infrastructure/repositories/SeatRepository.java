package dev.kostya.ticketplatform.infrastructure.repositories;

import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.integration.dto.SeatSyncDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SeatRepository
        extends JpaRepository<Seat,Long>,
        JpaSpecificationExecutor<Seat> {

    @Query("""
        SELECT new dev.kostya.ticketplatform.infrastructure.integration.dto.SeatSyncDto(
               s.id,
               s.rowNumber,
               s.seatNumber,
               s.seatType
        )
        FROM Seat s
        WHERE s.hall.id = :hallId
            AND s.deletedAt IS NULL
        ORDER BY s.rowNumber ASC, s.seatNumber ASC
        """)
    List<SeatSyncDto> findAllActiveByHallIdForIntegration(
            @Param("hallId")Long hallId
    );

    @Query("""
        SELECT COUNT(s) > 0 FROM Seat s
        WHERE s.hall.id = :hallId AND s.deletedAt IS NULL
        """)
    boolean existsByHallIdAndDeletedAtIsNull(@Param("hallId") Long hallId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Seat s
    SET s.deletedAt = :now,
        s.deletionOperationId = :opId,
        s.updatedAt = :now
    WHERE s.hall.id IN (
            SELECT h.id FROM Hall h
            WHERE h.venue.id IN (SELECT v.id FROM Venue v WHERE v.city.id = :cityId)
        )
        AND s.deletedAt IS NULL
    """)
    int softDeleteActiveByCityId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Seat s
    SET s.deletedAt = :now,
        s.deletionOperationId = :opId,
        s.updatedAt = :now
    WHERE s.hall.id IN (
            SELECT h.id FROM Hall h
            WHERE h.venue.id = :venueId
        )
        AND s.deletedAt IS NULL
    """)
    int softDeleteActiveByVenueId(
            @Param("venueId") Long venueId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Seat s
    SET s.deletedAt = :now,
        s.deletionOperationId = :opId,
        s.updatedAt = :now
    WHERE s.hall.id = :hallId
        AND s.deletedAt IS NULL
    """)
    int softDeleteActiveByHallId(
            @Param("hallId") Long hallId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Seat s
        SET s.deletedAt = NULL, s.deletionOperationId = NULL, s.updatedAt = :now
        WHERE s.hall.id IN (
            SELECT h.id FROM Hall h
            WHERE h.venue.id IN (SELECT v.id FROM Venue v WHERE v.city.id = :cityId)
        )
          AND s.deletionOperationId = :opId
        """)
    int restoreByCityIdAndOperationId(
            @Param("cityId") Long cityId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Seat s
        SET s.deletedAt = NULL, s.deletionOperationId = NULL, s.updatedAt = :now
        WHERE s.hall.id IN (SELECT h.id FROM Hall h WHERE h.venue.id = :venueId)
          AND s.deletionOperationId = :opId
        """)
    int restoreByVenueIdAndOperationId(
            @Param("venueId") Long venueId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Seat s
        SET s.deletedAt = NULL, s.deletionOperationId = NULL, s.updatedAt = :now
        WHERE s.hall.id = :hallId AND s.deletionOperationId = :opId
        """)
    int restoreByHallIdAndOperationId(
            @Param("hallId") Long hallId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Seat s
    SET s.deletedAt = NULL,
        s.deletionOperationId = NULL,
        s.updatedAt = :now
    WHERE s.deletionOperationId = :opId
    """)
    int restoreByOperationId(
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );
}
