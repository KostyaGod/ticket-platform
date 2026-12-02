package dev.kostya.ticketplatform.common.security;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.ScopedRole;

import java.util.Objects;

/**
 * Неизменяемое представление области доступа пользователя в JWT и SecurityContext.
 * Сериализуется в компактную строку: "10:*" (вся организация 10) или "10:25" (площадка 25 организации 10).
 */
public record AccessScope(
        Long organizationId,
        Long venueId,
        ScopedRole role
) {
    public boolean isOrganizationWide() {
        return venueId == null;
    }

    private boolean canAccessOrganization(Long targetOrdId) {
        return Objects.equals( this.organizationId, targetOrdId );
    }

    private boolean canAccessVenue(Long targetVenueId) {
        return Objects.equals( this.venueId, targetVenueId );
    }

    public boolean grantsOrganization(Long targetOrgId, Permission permission) {
        return isOrganizationWide()
                && canAccessOrganization( targetOrgId )
                && role.hasPermission( permission );
    }

    public boolean grantsVenue(Long targetOrgId, Long targetVenueId, Permission permission) {
        return canAccessOrganization( targetOrgId )
                && (isOrganizationWide() || canAccessVenue( targetVenueId ))
                && role.hasPermission( permission );
    }

    public String toCompactClaim() {
        return organizationId + ":" + (venueId == null ? "*" : venueId) + ":" + role.name();
    }

    public static AccessScope fromCompactClaim(String claim) {
        String[] parts = claim.split(":", 3);
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid scope claim format: " + claim);
        }

        Long orgId = Long.valueOf(parts[0]);
        Long venueId = "*".equals(parts[1]) ? null : Long.valueOf(parts[1]);
        ScopedRole scopedRole = ScopedRole.valueOf(parts[2]);
        return new AccessScope( orgId, venueId, scopedRole );
    }
}
