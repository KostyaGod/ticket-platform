package dev.kostya.ticketplatform.auth.security;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Расширение UserPrincipal внутри модуля auth, добавляющее идентификатор Redis-сессии
 * для эндпоинта GET /sessions/me. В другие модули не утекает.
 */
@Getter
public class AuthUserPrincipal extends UserPrincipal {
    private final UUID sessionId;

    public AuthUserPrincipal(
            Long id,
            Role role,
            UUID sessionId,
            List<AccessScope> scopes
    ) {
        super(id, role, scopes);
        this.sessionId = sessionId;
    }
}
