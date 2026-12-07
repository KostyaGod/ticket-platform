package dev.kostya.ticketplatform.auth.security;

import dev.kostya.ticketplatform.auth.security.handler.CustomAccessDeniedHandler;
import dev.kostya.ticketplatform.auth.security.handler.CustomAuthenticationEntryPoint;
import dev.kostya.ticketplatform.common.security.GatewayTrustAuthFilter;
import dev.kostya.ticketplatform.waitingroom.security.QueueTokenFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    private static final String[] WHITE_LIST_URL = {
            "/swagger-ui/**",
            "/v3/api-docs*/**",
            "/auth/**",
            "/ws",
            "/events/catalog",
            "/events/list",
            "/events/{id:[0-9]+}",
            "/event/sessions/{eventId:[0-9]+}",
            "/event/sessions/available-days/**"
    };
    private final CustomAuthenticationEntryPoint authenticationEntryPoint;
    private final CustomAccessDeniedHandler accessDeniedHandler;
    private final JwtAuthenticationFilter jwtFilter;
    private final QueueTokenFilter queueTokenFilter;
    private final GatewayTrustAuthFilter gatewayTrustAuthFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
                .authorizeHttpRequests(req -> req
                        .requestMatchers(WHITE_LIST_URL).permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(
                        jwtFilter,
                        UsernamePasswordAuthenticationFilter.class
                )
                .addFilterBefore(
                        gatewayTrustAuthFilter,
                        JwtAuthenticationFilter.class
                )
                .addFilterAfter(
                        queueTokenFilter,
                        UsernamePasswordAuthenticationFilter.class
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                );

        return http.build();
    }

    @Bean
    public FilterRegistrationBean<QueueTokenFilter> queueTokenFilterRegistration(
            QueueTokenFilter filter
    ) {
        FilterRegistrationBean<QueueTokenFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(
            JwtAuthenticationFilter filter
    ) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<GatewayTrustAuthFilter> gatewayTrustAuthFilterRegistration(
            GatewayTrustAuthFilter filter
    ) {
        FilterRegistrationBean<GatewayTrustAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
