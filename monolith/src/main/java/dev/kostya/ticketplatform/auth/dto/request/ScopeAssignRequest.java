package dev.kostya.ticketplatform.auth.dto.request;

import dev.kostya.ticketplatform.common.enums.ScopedRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ScopeAssignRequest(
        @NotNull(message = "Organization ID is required")
        @Positive(message = "Organization ID must be positive")
        Long organizationId,

        @Positive(message = "Venue ID must be positive")
        Long venueId,

        @NotNull(message = "ScopedRole is required")
        ScopedRole scopedRole
) {
}
