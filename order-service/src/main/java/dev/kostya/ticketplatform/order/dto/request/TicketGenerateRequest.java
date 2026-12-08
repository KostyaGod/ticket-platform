package dev.kostya.ticketplatform.order.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.Map;
import java.util.stream.Collectors;

public record TicketGenerateRequest(
        @NotNull(message = "Base price is required")
        @DecimalMin(value = "0.01", message = "Base price must be greater than 0")
        BigDecimal basePrice,

        Map<String, @NotNull @PositiveOrZero(message = "Surcharge must be non-negative") BigDecimal> surcharges
) {
    public Map<String, BigDecimal> normalizedSurcharges() {
        if (surcharges == null || surcharges.isEmpty()) {
            return Map.of();
        }

        return surcharges.entrySet().stream()
                .filter(e -> e.getKey() != null && !e.getKey().isBlank())
                .collect(Collectors.toMap(
                        e -> e.getKey().trim().toUpperCase(),
                        Map.Entry::getValue,
                        (existing, replacement) -> replacement
                ));
    }
}
