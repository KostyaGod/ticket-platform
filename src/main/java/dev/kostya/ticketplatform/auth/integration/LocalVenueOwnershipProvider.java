package dev.kostya.ticketplatform.auth.integration;

import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import dev.kostya.ticketplatform.infrastructure.repositories.VenueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class LocalVenueOwnershipProvider implements VenueOwnershipProvider {
    private final VenueRepository venueRepository;

    @Override
    public Optional<Long> findActiveVenueOrganizationId(Long venueId) {
        return venueRepository.findById( venueId )
                .filter( v -> !v.isDeleted() )
                .map( Venue::getOrganizationId );
    }

    @Override
    public boolean hasActiveVenues(Long organizationId) {
        return venueRepository.existsByOrganizationIdAndDeletedAtIsNull( organizationId );
    }
}
