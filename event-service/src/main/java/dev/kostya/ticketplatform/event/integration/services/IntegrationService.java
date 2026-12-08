package dev.kostya.ticketplatform.event.integration.services;

import dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface IntegrationService {
    void synchronize();
    void synchronizeCities();
    void synchronizeVenues();
    void synchronizeHalls();
    Optional<EventSessionSyncDto> getActiveSession(Long sessionId);
    List<EventSessionSyncDto> getActiveSessionsByIds(Collection<Long> sessionIds);
}
