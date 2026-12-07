package dev.kostya.ticketplatform.common.security;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;
import java.util.stream.Collectors;

@Getter
public class UserPrincipal implements UserDetails {
    private final Long id;
    private final Role role;
    private final UUID sessionId;
    private final List<AccessScope> scopes;
    private final Collection<? extends GrantedAuthority> authorities;

    public UserPrincipal(Long id, Role role) {
        this(id, role, null, List.of());
    }

    public UserPrincipal(Long id, Role role, List<AccessScope> scopes) {
        this(id, role, null, scopes);
    }

    public UserPrincipal(
            Long id,
            Role role,
            UUID sessionId,
            List<AccessScope> scopes
    ) {
        this.id = id;
        this.role = role;
        this.sessionId = sessionId;
        this.scopes = scopes == null ? List.of() : List.copyOf( scopes );
        this.authorities = buildAuthorities(role, this.scopes);
    }

    public boolean hasGlobalAccess() {
        return role == Role.ROLE_ADMIN || role == Role.ROLE_SERVER;
    }

    public boolean canPerformOnOrganization(Long orgId, Permission permission) {
        if (hasGlobalAccess()) {
            return true;
        }

        return orgId != null && permission != null
                && scopes.stream().anyMatch(
                        scope -> scope.grantsOrganization( orgId, permission )
        );
    }

    public boolean canPerformOnVenue(Long orgId, Long venueId, Permission permission) {
        if (hasGlobalAccess()) {
            return true;
        }

        return orgId != null && venueId != null && permission != null
                && scopes.stream().anyMatch(
                        s -> s.grantsVenue( orgId, venueId, permission )
        );
    }

    /** Организации, в которых у пользователя есть заданный пермишен на уровне всей организации (для фильтрации списков). */
    public Set<Long> organizationIdsWithPermission(Permission permission) {
        return scopes.stream()
                .filter(s -> s.isOrganizationWide() && s.role().hasPermission( permission ))
                .map( AccessScope::organizationId )
                .collect( Collectors.toUnmodifiableSet() );
    }

    /** Площадки, на которых у пользователя есть заданный пермишен (для фильтрации списков). */
    public Set<Long> explicitVenueIdsWithPermission(Permission permission) {
        return scopes.stream()
                .filter(s -> s.venueId() != null && s.role().hasPermission( permission ))
                .map( AccessScope::venueId )
                .collect( Collectors.toUnmodifiableSet() );
    }

    // Собирает роль + объединение всех прав из пропусков (нужно для грубой проверки @PreAuthorize в контроллерах)
    private static Collection<GrantedAuthority> buildAuthorities(Role role, List<AccessScope> scopes) {
        Set<GrantedAuthority> result = new LinkedHashSet<>();
        result.add(new SimpleGrantedAuthority(role.name()));

        if (role == Role.ROLE_ADMIN || role == Role.ROLE_SERVER) {
            for (Permission p : Permission.values()) {
                result.add(new SimpleGrantedAuthority(p.name()));
            }
        } else {
            for (AccessScope scope : scopes) {
                for (Permission p : scope.role().permissions()) {
                    result.add(new SimpleGrantedAuthority(p.name()));
                }
            }
        }
        return Collections.unmodifiableSet(result);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public @Nullable String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return "";
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
