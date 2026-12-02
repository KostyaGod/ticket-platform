package dev.kostya.ticketplatform.event.integration.dto;

public record VenueSnapshotDto(
        Long id,
        String name,
        Long organizationId,
        Long cityId
) {
}
