package dev.kostya.ticketplatform.common.security;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public final class GatewayHeaders {
    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLE = "X-User-Role";
    public static final String USER_SCOPES = "X-User-Scopes";
    public static final String SESSION_ID = "X-Session-Id";
    public static final String INTERNAL_SECRET = "X-Internal-Secret";

    public static final List<String> SENSITIVE_HEADERS = List.of(
            USER_ID,
            USER_ROLE,
            USER_SCOPES,
            SESSION_ID,
            INTERNAL_SECRET
    );

    private GatewayHeaders() {
    }

    // Кодирует список областей доступа в компактную строку для HTTP-заголовка
    public static String encodeScopes(List<AccessScope> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            return "";
        }
        return scopes.stream()
                .map(AccessScope::toCompactClaim)
                .collect(Collectors.joining(","));
    }

    // Декодирует компактную строку из HTTP-заголовка обратно в список областей доступа
    public static List<AccessScope> decodeScopes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(AccessScope::fromCompactClaim)
                .toList();
    }
}
