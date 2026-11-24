package dev.kostya.ticketplatform.order.dto.response;

import java.math.BigDecimal;

public record TicketGenerationResponse(
        Long eventSessionId,
        int generatedCount,
        BigDecimal minPrice,
        BigDecimal maxPrice
) {
}
