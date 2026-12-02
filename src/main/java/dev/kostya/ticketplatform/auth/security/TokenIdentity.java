package dev.kostya.ticketplatform.auth.security;

import dev.kostya.ticketplatform.common.enums.Role;

import java.util.UUID;

public record TokenIdentity(
        Long userId,
        Role role,
        UUID sessionId
) {
}
