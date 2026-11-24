package dev.kostya.ticketplatform.infrastructure.repositories;

import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.integration.dto.SeatSyncDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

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
        WHERE s.hall.id = :hallId AND s.deletedAt IS NULL
        ORDER BY s.rowNumber ASC, s.seatNumber ASC
        """)
    List<SeatSyncDto> findAllActiveByHallIdForIntegration(
            @Param("hallId")Long hallId
    );
}
