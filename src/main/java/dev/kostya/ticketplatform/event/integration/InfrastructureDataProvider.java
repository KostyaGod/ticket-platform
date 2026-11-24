package dev.kostya.ticketplatform.event.integration;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.event.integration.dto.CitySnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.HallSnapshotDto;
import dev.kostya.ticketplatform.event.integration.dto.VenueSnapshotDto;

public interface InfrastructureDataProvider {
    PageModel<CitySnapshotDto> getCities(int page, int size);

    PageModel<VenueSnapshotDto> getVenues(int page, int size);

    PageModel<HallSnapshotDto> getHalls(int page, int size);
}
