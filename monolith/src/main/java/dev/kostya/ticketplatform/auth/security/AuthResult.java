package dev.kostya.ticketplatform.auth.security;

import dev.kostya.ticketplatform.auth.dto.response.UserAccessResponse;

public record AuthResult(
        Tokens tokens,
        UserAccessResponse access
) {
}
