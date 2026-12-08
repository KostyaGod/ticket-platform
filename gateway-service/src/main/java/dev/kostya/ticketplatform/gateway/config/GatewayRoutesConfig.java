package dev.kostya.ticketplatform.gateway.config;

import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class GatewayRoutesConfig {
    private final GatewayProperties properties;

    @Bean
    public RouteLocator gatewayRoutes(RouteLocatorBuilder builder) {
        GatewayProperties.Services s = properties.getServices();
        return builder.routes()
                .route("auth-service", r -> r
                        .path("/auth/**", "/users/**", "/sessions/**", "/organizations/**")
                        .uri(s.getAuthUri()))
                .route("infrastructure-service", r -> r
                        .path("/cities/**", "/venues/**", "/halls/**", "/seats/**")
                        .uri(s.getInfrastructureUri()))
                .route("event-service", r -> r
                        .path("/events/**", "/event/sessions/**")
                        .uri(s.getEventUri()))
                .route("order-ws-service", r -> r
                        .path("/ws", "/ws/**")
                        .uri(s.getOrderWsUri()))
                .route("order-service", r -> r
                        .path("/tickets/**", "/holds/**", "/orders/**")
                        .uri(s.getOrderUri()))
                .route("waitingroom-service", r -> r
                        .path("/waiting-room/**")
                        .uri(s.getWaitingroomUri()))
                .route("auth-docs", r -> r.path("/v3/api-docs/auth")
                        .filters(f -> f.setPath("/v3/api-docs"))
                        .uri(s.getAuthUri()))
                .route("infrastructure-docs", r -> r.path("/v3/api-docs/infrastructure")
                        .filters(f -> f.setPath("/v3/api-docs"))
                        .uri(s.getInfrastructureUri()))
                .route("event-docs", r -> r.path("/v3/api-docs/event")
                        .filters(f -> f.setPath("/v3/api-docs"))
                        .uri(s.getEventUri()))
                .route("order-docs", r -> r.path("/v3/api-docs/order")
                        .filters(f -> f.setPath("/v3/api-docs"))
                        .uri(s.getOrderUri()))
                .route("waitingroom-docs", r -> r.path("/v3/api-docs/waitingroom")
                        .filters(f -> f.setPath("/v3/api-docs"))
                        .uri(s.getWaitingroomUri()))
                .build();
    }
}
