package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.order.dto.request.TicketGenerateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.TicketGenerationResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketResponse;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.integration.HallSeatProvider;
import dev.kostya.ticketplatform.order.integration.SessionDataProvider;
import dev.kostya.ticketplatform.order.integration.dto.HallSeatDto;
import dev.kostya.ticketplatform.order.integration.dto.SessionInfoDto;
import dev.kostya.ticketplatform.order.mapper.TicketMapper;
import dev.kostya.ticketplatform.order.repositories.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements TicketService {
    private final TicketRepository ticketRepository;
    private final HallSeatProvider hallSeatProvider;
    private final SessionDataProvider sessionDataProvider;
    private final TicketMapper ticketMapper;

    @Transactional
    @Override
    public TicketGenerationResponse generateForSession(Long sessionId, TicketGenerateRequest request) {
        if (ticketRepository.existsByEventSessionId(sessionId)) {
            throw new ConflictException("Tickets have already been generated for session " + sessionId);
        }

        SessionInfoDto session = sessionDataProvider.getRequiredSession( sessionId );
        if (!session.scheduled()) {
            throw new BadRequestException("Cannot generate tickets for a session that is not SCHEDULED");
        }

        List<HallSeatDto> seats = hallSeatProvider.getActiveSeatsByHallId( session.hallId() );
        if (seats.isEmpty()) {
            throw new BadRequestException("Hall " + session.hallId() + " has no active seats");
        }

        Map<String, BigDecimal> surcharges = request.normalizedSurcharges();
        List<Ticket> tickets = new ArrayList<>( seats.size() );
        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;

        for (HallSeatDto seat : seats) {
            BigDecimal surcharge = surcharges.getOrDefault( seat.seatType(), BigDecimal.ZERO );
            BigDecimal finalPrice = request.basePrice().add( surcharge );

            Ticket ticket = new Ticket();
            ticket.setEventSessionId( sessionId );
            ticket.setSeatId( seat.seatId() );
            ticket.setRowNumber( seat.rowNumber() );
            ticket.setSeatNumber( seat.seatNumber() );
            ticket.setSeatType( seat.seatType() );
            ticket.setPrice( finalPrice );
            ticket.setTicketStatus( TicketStatus.AVAILABLE );

            tickets.add(ticket);

            if (minPrice == null || finalPrice.compareTo( minPrice ) < 0) {
                minPrice = finalPrice;
            }
            if (maxPrice == null || finalPrice.compareTo( maxPrice ) > 0) {
                maxPrice = finalPrice;
            }
        }

        ticketRepository.saveAll( tickets );

        return new TicketGenerationResponse(
                sessionId,
                tickets.size(),
                minPrice,
                maxPrice
        );
    }

    @Transactional
    @Override
    public TicketResponse updatePrice(Long ticketId, TicketPriceUpdateRequest request) {
        Ticket ticket = ticketRepository.findById( ticketId )
                        .orElseThrow( () -> new EntityNotFoundException( "Ticket", ticketId ) );

        if (ticket.getTicketStatus() == TicketStatus.SOLD
                || ticket.getTicketStatus() == TicketStatus.RESERVED) {
            throw new ConflictException("Cannot change price of a ticket in state " + ticket.getTicketStatus());
        }

        ticketMapper.updateEntityFromDto( request, ticket );
        return ticketMapper.toResponse( ticket );
    }

    @Transactional
    @Override
    public TicketResponse updateStatus(Long ticketId, TicketStatusUpdateRequest request) {
        TicketStatus status = request.ticketStatus();

        if (status != TicketStatus.AVAILABLE && status != TicketStatus.BLOCKED) {
            throw new BadRequestException("Manual status transition is allowed only to AVAILABLE or BLOCKED");
        }

        Ticket ticket = ticketRepository.findById( ticketId )
                .orElseThrow( () -> new EntityNotFoundException( "Ticket", ticketId ) );

        if (ticket.getTicketStatus() == TicketStatus.SOLD
                || ticket.getTicketStatus() == TicketStatus.RESERVED) {
            throw new ConflictException("Cannot change status of a ticket in state " + ticket.getTicketStatus());
        }

        ticketMapper.updateEntityFromDto( request, ticket );
        return ticketMapper.toResponse( ticket );
    }
}
