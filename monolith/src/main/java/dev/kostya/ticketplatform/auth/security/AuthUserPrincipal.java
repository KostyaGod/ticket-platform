package dev.kostya.ticketplatform.auth.security;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Deprecated
@Getter
public class AuthUserPrincipal extends UserPrincipal {

    public AuthUserPrincipal(
            Long id,
            Role role,
            UUID sessionId,
            List<AccessScope> scopes
    ) {
        super(id, role, sessionId, scopes);
    }
}
