package dev.kostya.ticketplatform.auth.dto;

import dev.kostya.ticketplatform.auth.dto.response.UserAccessResponse;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class UserAccessResponseTest {

    @Test
    public void from_clientPrincipal_returnsEmptyPermissionsAndScopes() {
        UserPrincipal client = new UserPrincipal(5L, Role.ROLE_CLIENT);

        UserAccessResponse response = UserAccessResponse.from(client);

        assertEquals(5L, response.userId());
        assertEquals(Role.ROLE_CLIENT, response.role());
        assertFalse(response.globalAccess());
        assertTrue(response.permissions().isEmpty());
        assertTrue(response.scopes().isEmpty());
    }

    @Test
    public void from_staffPrincipal_unionsPermissionsAcrossAllScopes() {
        List<AccessScope> scopes = List.of(
                new AccessScope(10L, 100L, ScopedRole.CASHIER),
                new AccessScope(20L, null, ScopedRole.ANALYST)
        );
        UserPrincipal staff = new UserPrincipal(7L, Role.ROLE_STAFF, scopes);

        UserAccessResponse response = UserAccessResponse.from(staff);

        assertEquals(7L, response.userId());
        assertEquals(Role.ROLE_STAFF, response.role());
        assertFalse(response.globalAccess());
        assertEquals(scopes, response.scopes());
        assertTrue(response.permissions().contains(Permission.ORDER_SELL));
        assertTrue(response.permissions().contains(Permission.ANALYTICS_READ));
        assertFalse(response.permissions().contains(Permission.EVENT_WRITE));
    }

    @Test
    public void from_adminPrincipal_returnsGlobalAccessAndAllPermissions() {
        UserPrincipal admin = new UserPrincipal(1L, Role.ROLE_ADMIN);

        UserAccessResponse response = UserAccessResponse.from(admin);

        assertTrue(response.globalAccess());
        assertEquals(Set.of(Permission.values()), response.permissions());
        assertTrue(response.scopes().isEmpty());
    }
}
