package dev.kostya.ticketplatform.common.integration;

import dev.kostya.ticketplatform.common.security.GatewayHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class InternalRestClientFactory {
    private final String internalSecret;

    public InternalRestClientFactory(
            @Value("${app.security.internal-secret:dev-internal-secret-change-in-production}")
            String internalSecret
    ) {
        this.internalSecret = internalSecret;
    }

    public RestClient create(String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader(GatewayHeaders.INTERNAL_SECRET, internalSecret)
                .build();
    }
}
