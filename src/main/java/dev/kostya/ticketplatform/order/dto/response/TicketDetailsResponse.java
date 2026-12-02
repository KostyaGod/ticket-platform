package dev.kostya.ticketplatform.order.dto.response;

import dev.kostya.ticketplatform.common.dto.base.EntityAuditMetadata;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.TicketStatus;

import java.math.BigDecimal;

public record TicketDetailsResponse(
        Long id,
        Long eventSessionId,
        Long seatId,
        Integer rowNumber,
        Integer seatNumber,
        String seatType,
        BigDecimal price,
        TicketStatus ticketStatus,
        EntityAuditMetadata<Ticket> auditMetadata
) {
}
