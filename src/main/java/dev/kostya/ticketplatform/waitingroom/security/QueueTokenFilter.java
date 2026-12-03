package dev.kostya.ticketplatform.waitingroom.security;

import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class QueueTokenFilter extends OncePerRequestFilter {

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

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return true;
        }
        String path = request.getServletPath();
        return !isProtectedRequest(request);
    }

    // Пустышка: позже здесь будет проверка X-Queue-Token по userId и sessionId из пути
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        filterChain.doFilter(request, response);
    }

    private boolean isProtectedRequest(HttpServletRequest request) {
        String path = request.getServletPath();
        String method = request.getMethod();

        if (HttpMethod.GET.matches(method) && SEAT_MAP_PATH.matcher(path).matches()) {
            return true;
        }

        if (HttpMethod.POST.matches(method)) {
            return HOLDS_PATH.matcher(path).matches()
                    || CHECKOUT_PATH.matcher(path).matches();
        }

        return false;
    }
}
