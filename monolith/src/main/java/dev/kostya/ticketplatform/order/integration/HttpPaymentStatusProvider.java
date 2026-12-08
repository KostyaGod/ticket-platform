package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.common.integration.InternalRestClientFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class HttpPaymentStatusProvider implements PaymentStatusProvider {
    private final RestClient restClient;

    public HttpPaymentStatusProvider(
            InternalRestClientFactory restClientFactory,
            @Value("${services.payment.url:http://localhost:8085}") String baseUrl
    ) {
        this.restClient = restClientFactory.create(baseUrl);
    }

    @Override
    public boolean hasSucceededPayment(Long orderId) {
        Boolean paid = restClient.get()
                .uri("/internal/payments/orders/{orderId}/succeeded", orderId)
                .retrieve()
                .body(Boolean.class);
        return Boolean.TRUE.equals(paid);
    }
}