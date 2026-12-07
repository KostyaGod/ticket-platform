package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto;
import dev.kostya.ticketplatform.event.repositories.EventSessionRepository;
import dev.kostya.ticketplatform.order.integration.dto.SessionInfoDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class LocalSessionDataProvider implements SessionDataProvider {
    private final EventSessionRepository sessionRepository;

    @Override
    public SessionInfoDto getRequiredSession(Long sessionId) {
        EventSessionSyncDto syncDto = sessionRepository.findActiveWithDetailsById( sessionId )
                .orElseThrow( () -> new EntityNotFoundException( "EventSession", sessionId ) );

        return toDto(syncDto);
    }

    @Override
    public Map<Long, SessionInfoDto> getSessionsByIds(Collection<Long> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return Map.of();
        }

        return sessionRepository.findAllActiveWithDetailsByIdIn( sessionIds ).stream()
                .map( this::toDto )
                .collect( Collectors.toMap(
                        SessionInfoDto::sessionId,
                        Function.identity()
                ));
    }

    private SessionInfoDto toDto(EventSessionSyncDto syncDto) {
        return new SessionInfoDto(
                syncDto.sessionId(),
                syncDto.organizationId(),
                syncDto.venueId(),
                syncDto.hallId(),
                syncDto.eventName(),
                syncDto.venueName(),
                syncDto.hallName(),
                syncDto.scheduled(),
                syncDto.salesStartAt(),
                syncDto.salesEndAt(),
                syncDto.startAt()
        );
    }
}
