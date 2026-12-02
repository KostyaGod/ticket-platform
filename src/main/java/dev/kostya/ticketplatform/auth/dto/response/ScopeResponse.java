package dev.kostya.ticketplatform.auth.dto.response;

import dev.kostya.ticketplatform.auth.entity.Scope;
import dev.kostya.ticketplatform.common.enums.ScopedRole;

import java.time.Instant;

public record ScopeResponse(
        Long id,
        Long userId,
        Long organizationId,
        String organizationName,
        Long venueId,
        ScopedRole scopedRole,
        Instant createdAt
) {
    public static ScopeResponse from(Scope scope) {
        return new ScopeResponse(
                scope.getId(),
                scope.getUserId(),
                scope.getOrganizationId(),
                scope.getOrganization().getName(),
                scope.getVenueId(),
                scope.getScopedRole(),
                scope.getCreatedAt()
        );
    }
}
