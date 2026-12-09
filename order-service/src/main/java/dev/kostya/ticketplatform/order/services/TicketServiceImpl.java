package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.order.dto.request.TicketGenerateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.*;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.integration.HallSeatProvider;
import dev.kostya.ticketplatform.order.integration.SessionDataProvider;
import dev.kostya.ticketplatform.order.integration.dto.HallSeatDto;
import dev.kostya.ticketplatform.order.integration.dto.SessionInfoDto;
import dev.kostya.ticketplatform.order.mapper.TicketMapper;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.repositories.TicketRepository;
import dev.kostya.ticketplatform.order.websocket.SeatMapBroadcaster;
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
    private final SeatHoldRepository seatHoldRepository;
    private final SeatMapBroadcaster seatMapBroadcaster;
    private final SessionSnapshotRepository sessionSnapshotRepository;
    private final HallSeatProvider hallSeatProvider;
    private final SessionDataProvider sessionDataProvider;
    private final TicketMapper ticketMapper;
    private final AccessGuard accessGuard;

    @Transactional
    @Override
    public TicketGenerationResponse generateForSession(Long sessionId, TicketGenerateRequest request) {
        SessionInfoDto session = sessionDataProvider.getRequiredSession(sessionId);
        accessGuard.requireVenuePermission(
                session.organizationId(),
                session.venueId(),
                Permission.TICKET_WRITE
        );

        if (ticketRepository.existsByEventSessionId(sessionId)) {
            throw new ConflictException("Tickets have already been generated for session " + sessionId);
        }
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

        sessionSnapshotRepository.save( OrderSessionSnapshot.from(session) );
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
    public TicketDetailsResponse updatePrice(Long ticketId, TicketPriceUpdateRequest request) {
        Ticket ticket = ticketRepository.findById( ticketId )
                .orElseThrow( () -> new EntityNotFoundException( "Ticket", ticketId ) );

        requireSessionTicketWrite(ticket.getEventSessionId());

        if (ticket.getTicketStatus() == TicketStatus.SOLD
                || ticket.getTicketStatus() == TicketStatus.RESERVED) {
            throw new ConflictException("Cannot change price of a ticket in state " + ticket.getTicketStatus());
        }
        ensureTicketNotHeld(ticket);

        ticketMapper.updateEntityFromDto( request, ticket );
        return ticketMapper.toResponse( ticket );
    }

    @Transactional
    @Override
    public TicketDetailsResponse updateStatus(Long ticketId, TicketStatusUpdateRequest request) {
        TicketStatus status = request.ticketStatus();

        if (status != TicketStatus.AVAILABLE && status != TicketStatus.BLOCKED) {
            throw new BadRequestException("Manual status transition is allowed only to AVAILABLE or BLOCKED");
        }

        Ticket ticket = ticketRepository.findById( ticketId )
                .orElseThrow( () -> new EntityNotFoundException( "Ticket", ticketId ) );

        requireSessionTicketWrite(ticket.getEventSessionId());

        if (ticket.getTicketStatus() == TicketStatus.SOLD
                || ticket.getTicketStatus() == TicketStatus.RESERVED) {
            throw new ConflictException("Cannot change status of a ticket in state " + ticket.getTicketStatus());
        }
        ensureTicketNotHeld(ticket);

        ticketMapper.updateEntityFromDto( request, ticket );

        SeatMapItemStatus mapStatus = status == TicketStatus.BLOCKED
                ? SeatMapItemStatus.BLOCKED
                : SeatMapItemStatus.AVAILABLE;
        seatMapBroadcaster.broadcastSingle(
                ticket.getEventSessionId(),
                ticket.getId(),
                mapStatus,
                null
        );
        return ticketMapper.toResponse( ticket );
    }

    @Transactional(readOnly = true)
    @Override
    public SessionSeatMapResponse getSeatMap(Long sessionId, Long currentUserId) {
        return buildSeatMap(sessionId, currentUserId);
    }

    @Transactional(readOnly = true)
    @Override
    public SessionSeatMapResponse getAdminSeatMap(Long sessionId) {
        OrderSessionSnapshot snapshot = sessionSnapshotRepository.findById(sessionId)
                .orElseThrow(() -> new EntityNotFoundException("Tickets for session", sessionId));

        accessGuard.requireVenuePermission(
                snapshot.getOrganizationId(),
                snapshot.getVenueId(),
                Permission.TICKET_READ
        );

        return buildSeatMap(sessionId, null);
    }

    private SessionSeatMapResponse buildSeatMap(Long sessionId, Long currentUserId) {
        List<Ticket> tickets = ticketRepository
                .findAllByEventSessionIdOrderByRowNumberAscSeatNumberAsc(sessionId);
        if (tickets.isEmpty()) {
            return new SessionSeatMapResponse(sessionId, List.of(), 0);
        }

        List<Long> availableIds = tickets.stream()
                .filter(t -> t.getTicketStatus() == TicketStatus.AVAILABLE)
                .map(Ticket::getId)
                .toList();

        Map<Long, Long> holdOwners = seatHoldRepository.findHoldOwners(sessionId, availableIds);

        List<SeatMapItemResponse> seats = tickets.stream()
                .map(ticket -> ticketMapper.toResponse(
                        ticket,
                        resolveMapStatus(
                                ticket,
                                holdOwners.get(ticket.getId()),
                                currentUserId
                        )
                ))
                .toList();

        long remainingTtl = 0;
        if (currentUserId != null && holdOwners.containsValue(currentUserId)) {
            remainingTtl = seatHoldRepository.findUserHolds(sessionId, currentUserId)
                    .remainingTtlSeconds();
        }
        return new SessionSeatMapResponse(sessionId, seats, remainingTtl);
    }

    private SeatMapItemStatus resolveMapStatus(Ticket ticket, Long ownerId, Long currentUserId) {
        return switch (ticket.getTicketStatus()) {
            case SOLD -> SeatMapItemStatus.SOLD;
            case RESERVED -> SeatMapItemStatus.HELD;
            case BLOCKED -> SeatMapItemStatus.BLOCKED;
            case AVAILABLE -> {
                if (ownerId == null) {
                    yield SeatMapItemStatus.AVAILABLE;
                }

                yield ownerId.equals(currentUserId)
                        ? SeatMapItemStatus.HELD_BY_ME
                        : SeatMapItemStatus.HELD;
            }
        };
    }

    private void ensureTicketNotHeld(Ticket ticket) {
        Map<Long, Long> holdOwners = seatHoldRepository.findHoldOwners(
                ticket.getEventSessionId(),
                List.of(ticket.getId())
        );
        if (holdOwners.containsKey(ticket.getId())) {
            throw new ConflictException("Ticket " + ticket.getId() + " is currently held by a user");
        }
    }

    private void requireSessionTicketWrite(Long sessionId) {
        OrderSessionSnapshot snapshot = sessionSnapshotRepository.findById(sessionId)
                .orElseThrow(() -> new EntityNotFoundException("Tickets for session", sessionId));

        accessGuard.requireVenuePermission(
                snapshot.getOrganizationId(),
                snapshot.getVenueId(),
                Permission.TICKET_WRITE
        );
    }
}
