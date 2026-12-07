package dev.kostya.ticketplatform.waitingroom.security;

import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.services.QueueTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Deprecated
@Component
@RequiredArgsConstructor
public class QueueTokenFilter extends OncePerRequestFilter {
    public static final String QUEUE_TOKEN_HEADER = "X-Queue-Token";

    private static final Pattern SEAT_MAP_PATH = Pattern.compile(
            "^/tickets/sessions/(\\d+)/seat-map$"
    );
    private static final Pattern HOLDS_PATH = Pattern.compile(
            "^/holds/sessions/(\\d+)$"
    );
    private static final Pattern CHECKOUT_PATH = Pattern.compile(
            "^/orders/sessions/(\\d+)/(?:checkout|cashier/checkout)$"
    );

    private final WaitingRoomProperties properties;
    private final QueueTokenService queueTokenService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return true;
        }
        return extractProtectedSessionId(request).isEmpty();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Optional<Long> sessionIdOpt = extractProtectedSessionId(request);
        if (sessionIdOpt.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
            filterChain.doFilter(request, response);
            return;
        }

        String queueToken = request.getHeader(QUEUE_TOKEN_HEADER);
        if (!queueTokenService.isValidToken(
                queueToken, principal.getId(), sessionIdOpt.get())
        ) {
            writeForbiddenResponse(response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private Optional<Long> extractProtectedSessionId(HttpServletRequest request) {
        String path = request.getServletPath();
        String method = request.getMethod();

        if (HttpMethod.GET.matches(method)) {
            return matchSessionId(SEAT_MAP_PATH, path);
        }

        if (HttpMethod.POST.matches(method)) {
            return matchSessionId(HOLDS_PATH, path)
                    .or(() -> matchSessionId(CHECKOUT_PATH, path));
        }

        return Optional.empty();
    }

    private Optional<Long> matchSessionId(Pattern pattern, String path) {
        Matcher matcher = pattern.matcher(path);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.valueOf(matcher.group(1)));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private void writeForbiddenResponse(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("""
                {
                    "status": 403,
                    "error": "Forbidden",
                    "message": "Valid X-Queue-Token header is required for this session"
                }
                """);
    }
}
