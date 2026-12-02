package dev.kostya.ticketplatform.common.security;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component("access")
public class AccessGuard {

    public UserPrincipal currentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
            throw new UnauthorizedException("User is not authenticated");
        }
        return principal;
    }

    public void requireOrganizationPermission(Long organizationId, Permission permission) {
        if (!currentPrincipal().canPerformOnOrganization( organizationId, permission )) {
            throw new ForbiddenException(
                    "Missing permission " + permission + " for organization " + organizationId
            );
        }
    }

    public void requireVenuePermission(Long organizationId, Long venueId, Permission permission) {
        if (!currentPrincipal().canPerformOnVenue( organizationId, venueId, permission )) {
            throw new ForbiddenException(
                    "Missing permission " + permission + " for venue " + venueId
            );
        }
    }

    // SpEL: @PreAuthorize("@access.canOrg(#id, 'ORGANIZATION_READ')")
    public boolean canOrg(Long organizationId, String permission) {
        return currentPrincipal().canPerformOnOrganization( organizationId, Permission.valueOf( permission ) );
    }

    public boolean canVenue(Long organizationId, Long venueId, String permission) {
        return currentPrincipal().canPerformOnVenue( organizationId, venueId, Permission.valueOf( permission ) );
    }
}
