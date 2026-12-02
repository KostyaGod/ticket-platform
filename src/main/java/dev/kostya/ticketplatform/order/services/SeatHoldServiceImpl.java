package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.order.access.RoomAccessValidator;
import dev.kostya.ticketplatform.order.config.HoldProperties;
import dev.kostya.ticketplatform.order.dto.request.SeatHoldRequest;
import dev.kostya.ticketplatform.order.dto.response.HoldStateResponse;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SeatHoldServiceImpl implements SeatHoldService {
    private final SeatHoldRepository seatHoldRepository;
    private final TicketRepository ticketRepository;
    private final SessionSnapshotRepository sessionSnapshotRepository;
    private final RoomAccessValidator roomAccessValidator;
    private final HoldProperties holdProperties;

    @Override
    @Transactional(readOnly = true)
    public HoldStateResponse holdSeats(
            Long userId,
            Role role,
            SeatHoldRequest request
    ) {
        Long sessionId = request.sessionId();
        Set<Long> ticketIds = request.ticketIds();

        roomAccessValidator.validateAccess( sessionId,userId, role );


        OrderSessionSnapshot session = sessionSnapshotRepository.findById( sessionId )
                .orElseThrow( () -> new EntityNotFoundException( "Tickets for session", sessionId ) );


        if (!session.isSalesOpen(Instant.now())) {
            throw new BadRequestException("Sales are not open for session " + sessionId);
        }

        List<Ticket> tickets = ticketRepository.findAllByIdIn( ticketIds );
        if (tickets.size() != ticketIds.size()) {
            throw new EntityNotFoundException("One or more requested tickets were not found");
        }

        for (Ticket ticket : tickets) {
            if (!ticket.getEventSessionId().equals(sessionId)) {
                throw new BadRequestException(
                        "Ticket " + ticket.getId() + " does not belong to session " + sessionId
                );
            }

            if (ticket.getTicketStatus() != TicketStatus.AVAILABLE) {
                throw new ConflictException(
                        "Ticket " + ticket.getId() + " is not available (status: " + ticket.getTicketStatus() + ")"
                );
            }
        }

        HoldOperationResult result = seatHoldRepository.holdTickets(
                sessionId,
                userId,
                ticketIds,
                holdProperties.resolvePolicy( role )
        );

        return switch (result.status()) {
            case OK -> new HoldStateResponse(
                    sessionId,
                    result.heldTicketIds(),
                    result.remainingTtlSeconds()
            );
            case CONFLICT -> throw new ConflictException(
                    "Ticket " + result.conflictTicketId() + " is already held by another user"
            );
            case LIMIT_EXCEEDED -> throw new BadRequestException(
                    "Maximum held seats limit exceeded: " + result.maxSeats()
            );
        };
    }

    @Override
    public HoldStateResponse releaseSeats(Long userId, SeatHoldRequest request) {
        UserHoldState updatedState = seatHoldRepository.releaseTickets(
                request.sessionId(),
                userId,
                request.ticketIds()
        );

        return HoldStateResponse.from( request.sessionId(), updatedState );
    }

    @Override
    public HoldStateResponse getUserHolds(Long sessionId, Long userId) {
        UserHoldState state = seatHoldRepository.findUserHolds( sessionId, userId );

        return HoldStateResponse.from( sessionId, state );
    }
}
