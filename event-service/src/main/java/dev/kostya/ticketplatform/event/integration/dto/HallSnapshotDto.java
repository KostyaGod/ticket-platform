package dev.kostya.ticketplatform.event.integration.dto;

public record HallSnapshotDto(
        Long id,
        String name,
        Long venueId
) {
}
