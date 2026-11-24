package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.order.dto.request.TicketGenerateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.TicketGenerationResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketResponse;

public interface TicketService {

    TicketGenerationResponse generateForSession(Long sessionId, TicketGenerateRequest request);

    TicketResponse updatePrice(Long ticketId, TicketPriceUpdateRequest request);

    TicketResponse updateStatus(Long ticketId, TicketStatusUpdateRequest request);
}
