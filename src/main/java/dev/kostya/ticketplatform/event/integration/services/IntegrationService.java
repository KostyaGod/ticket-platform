package dev.kostya.ticketplatform.event.integration.services;

import dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto;

import java.util.List;

public interface IntegrationService {
    void synchronize();
    void synchronizeCities();
    void synchronizeVenues();
    void synchronizeHalls();
}
