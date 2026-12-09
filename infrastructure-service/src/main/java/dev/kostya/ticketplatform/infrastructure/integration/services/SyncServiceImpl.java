package dev.kostya.ticketplatform.infrastructure.integration.services;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.infrastructure.repositories.CityRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.HallRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import dev.kostya.ticketplatform.infrastructure.integration.dto.CitySyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.HallSyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.SeatSyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.VenueSyncDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SyncServiceImpl implements SyncService {
    private final CityRepository cityRepository;
    private final VenueRepository venueRepository;
    private final HallRepository hallRepository;
    private final SeatRepository seatRepository;

    @Override
    public PageModel<CitySyncDto> getCities(Pageable pageable) {
        Page<CitySyncDto> page = cityRepository.findAllForSync( pageable );

        return new PageModel<>( page );
    }

    @Override
    public PageModel<VenueSyncDto> getVenues(Pageable pageable) {
        Page<VenueSyncDto> page = venueRepository.findAllForSync( pageable );

        return new PageModel<>( page );
    }

    @Override
    public PageModel<HallSyncDto> getHalls(Pageable pageable) {
        Page<HallSyncDto> page = hallRepository.findAllForSync( pageable );

        return new PageModel<>( page );
    }

    @Override
    public List<SeatSyncDto> getSeats(Long hallId) {
        return seatRepository.findAllActiveByHallIdForIntegration( hallId );
    }

    @Override
    public Optional<Long> findActiveVenueOrganizationId(Long venueId) {
        return venueRepository.findByIdAndDeletedAtIsNull(venueId)
                .map(Venue::getOrganizationId);
    }

    @Override
    public boolean hasActiveVenues(Long organizationId) {
        return venueRepository.existsByOrganizationIdAndDeletedAtIsNull(organizationId);
    }
}
