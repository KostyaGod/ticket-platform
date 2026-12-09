package dev.kostya.ticketplatform.auth.integration;

import dev.kostya.ticketplatform.common.integration.InternalRestClientFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Component
public class HttpVenueOwnershipProvider implements VenueOwnershipProvider {
    private final RestClient restClient;

    public HttpVenueOwnershipProvider(
            InternalRestClientFactory restClientFactory,
            @Value("${services.infrastructure.url:http://localhost:8082}") String baseUrl
    ) {
        this.restClient = restClientFactory.create(baseUrl);
    }

    @Override
    public Optional<Long> findActiveVenueOrganizationId(Long venueId) {
        try {
            Long orgId = restClient.get()
                    .uri("/internal/infrastructure/sync/venues/{venueId}/organization-id", venueId)
                    .retrieve()
                    .body(Long.class);
            return Optional.ofNullable(orgId);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    @Override
    public boolean hasActiveVenues(Long organizationId) {
        Boolean exists = restClient.get()
                .uri("/internal/infrastructure/sync/organizations/{organizationId}/venues/exists", organizationId)
                .retrieve()
                .body(Boolean.class);
        return Boolean.TRUE.equals(exists);
    }
}
