package dev.kostya.ticketplatform.auth.integration;

import java.util.Optional;

public interface VenueOwnershipProvider {
    /**
     * Возвращает organizationId активной площадки или Optional.empty(), если площадка не найдена/удалена.
     */
    Optional<Long> findActiveVenueOrganizationId(Long venueId);

    /**
     * Проверяет, есть ли у организации активные (неудалённые) площадки.
     */
    boolean hasActiveVenues(Long organizationId);
}
