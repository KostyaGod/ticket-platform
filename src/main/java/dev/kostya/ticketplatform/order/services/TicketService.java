package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.dto.request.TicketGenerateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.SessionSeatMapResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketGenerationResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketDetailsResponse;

public interface TicketService {

    TicketGenerationResponse generateForSession(Long sessionId, TicketGenerateRequest request);

    TicketDetailsResponse updatePrice(Long ticketId, TicketPriceUpdateRequest request);

    TicketDetailsResponse updateStatus(Long ticketId, TicketStatusUpdateRequest request);

    SessionSeatMapResponse getSeatMap(Long sessionId, Long currentUserId);

    SessionSeatMapResponse getAdminSeatMap(Long sessionId);
}
