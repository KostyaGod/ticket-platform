package dev.kostya.ticketplatform.auth.dto.response;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.UserPrincipal;

import java.util.*;

public record UserAccessResponse(
        Long userId,
        Role role,
        boolean globalAccess,
        Set<Permission> permissions,
        List<AccessScope> scopes
) {
    public static UserAccessResponse from(UserPrincipal principal) {
        Set<Permission> effectivePermissions = principal.hasGlobalAccess()
                ? EnumSet.allOf(Permission.class)
                : collectScopedPermissions(principal.getScopes());

        return new UserAccessResponse(
                principal.getId(),
                principal.getRole(),
                principal.hasGlobalAccess(),
                Collections.unmodifiableSet(effectivePermissions),
                principal.getScopes()
        );
    }

    private static Set<Permission> collectScopedPermissions(List<AccessScope> scopes) {
        EnumSet<Permission> result = EnumSet.noneOf(Permission.class);
        for ( AccessScope scope : scopes ) {
            result.addAll(scope.role().permissions());
        }
        return result;
    }
}
