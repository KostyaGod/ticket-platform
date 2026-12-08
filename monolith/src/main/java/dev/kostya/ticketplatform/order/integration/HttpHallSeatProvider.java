package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.common.integration.InternalRestClientFactory;
import dev.kostya.ticketplatform.order.integration.dto.HallSeatDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class HttpHallSeatProvider implements HallSeatProvider {
    private final RestClient restClient;

    public HttpHallSeatProvider(
            InternalRestClientFactory restClientFactory,
            @Value("${services.infrastructure.url:http://localhost:8082}") String baseUrl
    ) {
        this.restClient = restClientFactory.create(baseUrl);
    }

    @Override
    public List<HallSeatDto> getActiveSeatsByHallId(Long hallId) {
        List<RemoteSeatDto> seats = restClient.get()
                .uri("/internal/infrastructure/sync/seats/{hallId}", hallId)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (seats == null) {
            return List.of();
        }

        return seats.stream()
                .map(s -> new HallSeatDto(
                        s.id(),
                        s.rowNumber(),
                        s.seatNumber(),
                        s.seatType()
                ))
                .toList();
    }
    private record RemoteSeatDto(Long id, Integer rowNumber, Integer seatNumber, String seatType) {}
}
