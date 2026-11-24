package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.order.integration.dto.SessionInfoDto;

import java.util.Collection;
import java.util.Map;

public interface SessionDataProvider {
    SessionInfoDto getRequiredSession(Long sessionId);
    Map<Long, SessionInfoDto> getSessionsByIds(Collection<Long> sessionIds);
}
