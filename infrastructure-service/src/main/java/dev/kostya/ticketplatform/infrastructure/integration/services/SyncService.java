package dev.kostya.ticketplatform.infrastructure.integration.services;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.infrastructure.integration.dto.CitySyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.HallSyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.SeatSyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.VenueSyncDto;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface SyncService {
    PageModel<CitySyncDto> getCities(Pageable pageable);
    PageModel<VenueSyncDto> getVenues(Pageable pageable);
    PageModel<HallSyncDto> getHalls(Pageable pageable);
    List<SeatSyncDto> getSeats(Long hallId);
    Optional<Long> findActiveVenueOrganizationId(Long venueId);
    boolean hasActiveVenues(Long organizationId);
}
