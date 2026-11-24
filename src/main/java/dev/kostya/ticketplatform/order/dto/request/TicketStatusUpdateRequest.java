package dev.kostya.ticketplatform.order.dto.request;

import dev.kostya.ticketplatform.order.enums.TicketStatus;
import jakarta.validation.constraints.NotNull;

public record TicketStatusUpdateRequest(
        @NotNull(message = "Ticket status is required")
        TicketStatus ticketStatus
) {
}
