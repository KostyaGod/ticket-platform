package dev.kostya.ticketplatform.common.security;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.exception.UnauthorizedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class UserPrincipalAndAccessGuardTest {

    private final AccessGuard accessGuard = new AccessGuard();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void accessScope_compactClaimRoundTrip() {
        AccessScope orgWide = new AccessScope(10L, null, ScopedRole.MANAGER);
        assertEquals("10:*:MANAGER", orgWide.toCompactClaim());
        assertEquals(orgWide, AccessScope.fromCompactClaim("10:*:MANAGER"));

        AccessScope venueScoped = new AccessScope(10L, 25L, ScopedRole.CASHIER);
        assertEquals("10:25:CASHIER", venueScoped.toCompactClaim());
        assertEquals(venueScoped, AccessScope.fromCompactClaim("10:25:CASHIER"));

        assertThrows(IllegalArgumentException.class, () -> AccessScope.fromCompactClaim("invalid"));
    }

    @Test
    void userPrincipal_adminHasGlobalAccessAndAllPermissions() {
        UserPrincipal admin = new UserPrincipal(1L, Role.ROLE_ADMIN);

        assertTrue(admin.hasGlobalAccess());
        assertTrue(admin.canPerformOnOrganization(999L, Permission.ORGANIZATION_WRITE));
        assertTrue(admin.canPerformOnVenue(999L, 888L, Permission.ORDER_SELL));

        Set<String> authorities = admin.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        assertTrue(authorities.contains("ROLE_ADMIN"));
        for (Permission permission : Permission.values()) {
            assertTrue(authorities.contains(permission.name()));
        }
    }

    @Test
    void userPrincipal_staffPermissionsRespectOrganizationAndVenueBoundaries() {
        UserPrincipal staff = new UserPrincipal(
                2L,
                Role.ROLE_STAFF,
                List.of(
                        new AccessScope(10L, null, ScopedRole.MANAGER),
                        new AccessScope(20L, 200L, ScopedRole.CASHIER)
                )
        );

        assertFalse(staff.hasGlobalAccess());

        // Org-wide MANAGER on org 10 grants both org and any venue in org 10
        assertTrue(staff.canPerformOnOrganization(10L, Permission.EVENT_WRITE));
        assertTrue(staff.canPerformOnVenue(10L, 105L, Permission.EVENT_WRITE));
        assertFalse(staff.canPerformOnVenue(10L, 105L, Permission.ORDER_SELL));
        assertFalse(staff.canPerformOnOrganization(20L, Permission.EVENT_WRITE));

        // Venue-scoped CASHIER on org 20, venue 200
        assertTrue(staff.canPerformOnVenue(20L, 200L, Permission.ORDER_SELL));
        assertFalse(staff.canPerformOnVenue(20L, 201L, Permission.ORDER_SELL));
        assertFalse(staff.canPerformOnOrganization(20L, Permission.ORDER_READ));

        assertEquals(Set.of(10L), staff.organizationIdsWithPermission(Permission.EVENT_READ));
        assertEquals(Set.of(200L), staff.explicitVenueIdsWithPermission(Permission.ORDER_SELL));
    }

    @Test
    void accessGuard_unauthenticated_throwsUnauthorizedException() {
        assertThrows(UnauthorizedException.class, accessGuard::currentPrincipal);
        assertThrows(UnauthorizedException.class,
                () -> accessGuard.requireOrganizationPermission(10L, Permission.ORGANIZATION_READ));
    }

    @Test
    void accessGuard_checksPermissionsAndThrowsForbiddenWhenMissing() {
        UserPrincipal staff = new UserPrincipal(
                2L,
                Role.ROLE_STAFF,
                List.of(new AccessScope(10L, 100L, ScopedRole.CASHIER))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(staff, null, staff.getAuthorities())
        );

        assertDoesNotThrow(() -> accessGuard.requireVenuePermission(10L, 100L, Permission.ORDER_SELL));
        assertTrue(accessGuard.canVenue(10L, 100L, "ORDER_SELL"));
        assertFalse(accessGuard.canVenue(10L, 101L, "ORDER_SELL"));
        assertFalse(accessGuard.canOrg(10L, "ORGANIZATION_READ"));

        assertThrows(ForbiddenException.class,
                () -> accessGuard.requireVenuePermission(10L, 101L, Permission.ORDER_SELL));
        assertThrows(ForbiddenException.class,
                () -> accessGuard.requireOrganizationPermission(10L, Permission.ORGANIZATION_READ));
    }
}
