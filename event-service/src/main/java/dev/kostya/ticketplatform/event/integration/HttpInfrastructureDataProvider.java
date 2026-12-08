package dev.kostya.ticketplatform.event.integration;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.integration.InternalRestClientFactory;
import dev.kostya.ticketplatform.event.integration.dto.CitySnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.HallSnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.VenueSnapshotDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class HttpInfrastructureDataProvider implements InfrastructureDataProvider {
    private final RestClient restClient;

    public HttpInfrastructureDataProvider(
            InternalRestClientFactory restClientFactory,
            @Value("${services.infrastructure.url:http://localhost:8082}") String baseUrl
    ) {
        this.restClient = restClientFactory.create(baseUrl);
    }


    @Override
    public PageModel<CitySnapshotDto> getCities(int page, int size) {
        return restClient.get()
                .uri("/internal/infrastructure/sync/cities?page={page}&size={size}", page, size)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    @Override
    public PageModel<VenueSnapshotDto> getVenues(int page, int size) {
        return restClient.get()
                .uri("/internal/infrastructure/sync/venues?page={page}&size={size}", page, size)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    @Override
    public PageModel<HallSnapshotDto> getHalls(int page, int size) {
        return restClient.get()
                .uri("/internal/infrastructure/sync/halls?page={page}&size={size}", page, size)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }
}
