package dev.kostya.ticketplatform.infrastructure.integration.dto;


public record HallSyncDto(
        Long id,
        String name,
        Long venueId
) {
}
