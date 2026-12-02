package dev.kostya.ticketplatform.event.services;

import dev.kostya.ticketplatform.common.events.infrastructure.*;
import dev.kostya.ticketplatform.event.integration.dto.CitySnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.HallSnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.VenueSnapshotDto;

import java.util.List;

public interface InfrastructureSnapshotService {
    void upsertCitySnapshot(CitySyncedEvent event);

    void upsertVenueSnapshot(VenueSyncedEvent event);

    void upsertHallSnapshot(HallSyncedEvent event);

    void handleEntityDeleted(InfrastructureEntityDeletedEvent event);

    void handleEntityRestored(InfrastructureEntityRestoredEvent event);


    void saveAllCitiesByDto(List<CitySnapshotDto> cities);

    void saveAllVenuesByDto(List<VenueSnapshotDto> venues);

    void saveAllHallsByDto(List<HallSnapshotDto> halls);
}
