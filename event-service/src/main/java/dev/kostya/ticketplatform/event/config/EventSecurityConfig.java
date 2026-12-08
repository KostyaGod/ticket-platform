package dev.kostya.ticketplatform.event.config;

import dev.kostya.ticketplatform.common.security.GatewayTrustAuthFilter;
import dev.kostya.ticketplatform.common.security.handler.JsonAccessDeniedHandler;
import dev.kostya.ticketplatform.common.security.handler.JsonAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class EventSecurityConfig {
    private final GatewayTrustAuthFilter gatewayTrustAuthFilter;
    private final JsonAuthenticationEntryPoint authenticationEntryPoint;
    private final JsonAccessDeniedHandler accessDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(STATELESS))
                .authorizeHttpRequests(req -> req
                        .requestMatchers(HttpMethod.GET,
                                "/events/catalog",
                                "/events/list",
                                "/events/{id:[0-9]+}",
                                "/event/sessions/{eventId:[0-9]+}",
                                "/event/sessions/available-days/**"
                        ).permitAll()
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs*/**",
                                "/actuator/health", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/internal/**").hasRole("SERVER")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(gatewayTrustAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .build();
    }

    @Bean
    public FilterRegistrationBean<GatewayTrustAuthFilter> gatewayTrustAuthFilterRegistration(
            GatewayTrustAuthFilter filter
    ) {
        FilterRegistrationBean<GatewayTrustAuthFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }
}