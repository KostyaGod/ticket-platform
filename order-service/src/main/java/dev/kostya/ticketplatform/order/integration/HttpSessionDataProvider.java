package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.integration.InternalRestClientFactory;
import dev.kostya.ticketplatform.order.integration.dto.SessionInfoDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class HttpSessionDataProvider implements SessionDataProvider {
    private final RestClient restClient;

    public HttpSessionDataProvider(
            InternalRestClientFactory restClientFactory,
            @Value("${services.event.url:http://localhost:8083}") String baseUrl
    ) {
        this.restClient = restClientFactory.create(baseUrl);
    }

    @Override
    public SessionInfoDto getRequiredSession(Long sessionId) {
        try {
            SessionInfoDto dto = restClient.get()
                    .uri("/internal/event/sessions/{sessionId}", sessionId)
                    .retrieve()
                    .body(SessionInfoDto.class);
            if (dto == null) {
                throw new EntityNotFoundException("EventSession", sessionId);
            }
            return dto;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new EntityNotFoundException("EventSession", sessionId);
        }
    }

    @Override
    public Map<Long, SessionInfoDto> getSessionsByIds(Collection<Long> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return Map.of();
        }
        String idsParam = sessionIds.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        List<SessionInfoDto> sessions = restClient.get()
                .uri("/internal/event/sessions?ids={ids}", idsParam)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (sessions == null || sessions.isEmpty()) {
            return Map.of();
        }
        return sessions.stream()
                .collect(Collectors.toMap(SessionInfoDto::sessionId, Function.identity()));
    }
}
