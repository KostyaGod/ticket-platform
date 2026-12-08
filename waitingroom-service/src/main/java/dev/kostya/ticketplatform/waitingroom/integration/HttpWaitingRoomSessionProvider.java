package dev.kostya.ticketplatform.waitingroom.integration;

import dev.kostya.ticketplatform.common.integration.InternalRestClientFactory;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Component
public class HttpWaitingRoomSessionProvider implements WaitingRoomSessionProvider {
    private final RestClient restClient;

    public HttpWaitingRoomSessionProvider(
            InternalRestClientFactory restClientFactory,
            @Value("${services.order.url:http://localhost:8084}") String baseUrl
    ) {
        this.restClient = restClientFactory.create(baseUrl);
    }

    @Override
    public Optional<WaitingRoomSessionInfo> findSession(Long sessionId) {
        try {
            WaitingRoomSessionInfo info = restClient.get()
                    .uri("/internal/order/sessions/{sessionId}", sessionId)
                    .retrieve()
                    .body(WaitingRoomSessionInfo.class);
            return Optional.ofNullable(info);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }
}