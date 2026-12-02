package dev.kostya.ticketplatform.infrastructure.integration.dto;


public record VenueSyncDto(
        Long id,
        String name,
        Long organizationId,
        Long cityId
) {
}
