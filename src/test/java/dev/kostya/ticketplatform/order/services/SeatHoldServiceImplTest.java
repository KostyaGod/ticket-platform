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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatHoldServiceImplTest {

    @Mock
    private SeatHoldRepository seatHoldRepository;
    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private SessionSnapshotRepository sessionSnapshotRepository;
    @Mock
    private RoomAccessValidator roomAccessValidator;
    @Spy
    private HoldProperties holdProperties = new HoldProperties();

    @InjectMocks
    private SeatHoldServiceImpl seatHoldService;

    private OrderSessionSnapshot openSession;
    private Ticket ticket;

    @BeforeEach
    void setUp() {
        Instant now = Instant.now();
        openSession = new OrderSessionSnapshot();
        openSession.setId(10L);
        openSession.setScheduled(true);
        openSession.setSalesStartAt(now.minus(1, ChronoUnit.HOURS));
        openSession.setSalesEndAt(now.plus(1, ChronoUnit.HOURS));

        ticket = new Ticket();
        ticket.setId(100L);
        ticket.setEventSessionId(10L);
        ticket.setTicketStatus(TicketStatus.AVAILABLE);
    }

    @Test
    void holdSeats_ok_returnsHoldStateResponse() {
        SeatHoldRequest request = new SeatHoldRequest(Set.of(100L));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllByIdIn(Set.of(100L))).thenReturn(List.of(ticket));
        when(seatHoldRepository.holdTickets(eq(10L), eq(5L), eq(Set.of(100L)), any(HoldProperties.Policy.class)))
                .thenReturn(HoldOperationResult.ok(90L, List.of(100L)));

        HoldStateResponse response = seatHoldService.holdSeats(10L, 5L, Role.ROLE_CLIENT, request);

        verify(roomAccessValidator).validateAccess(10L, 5L, Role.ROLE_CLIENT);
        assertEquals(10L, response.sessionId());
        assertEquals(List.of(100L), response.heldTicketIds());
        assertEquals(90L, response.remainingTtlSeconds());
    }

    @Test
    void holdSeats_conflictInRedis_throwsConflictException() {
        SeatHoldRequest request = new SeatHoldRequest(Set.of(100L));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllByIdIn(Set.of(100L))).thenReturn(List.of(ticket));
        when(seatHoldRepository.holdTickets(eq(10L), eq(5L), eq(Set.of(100L)), any(HoldProperties.Policy.class)))
                .thenReturn(HoldOperationResult.conflict(100L));

        assertThrows(ConflictException.class,
                () -> seatHoldService.holdSeats(10L, 5L, Role.ROLE_CLIENT, request));
    }

    @Test
    void holdSeats_limitExceeded_throwsBadRequestException() {
        SeatHoldRequest request = new SeatHoldRequest(Set.of(100L));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllByIdIn(Set.of(100L))).thenReturn(List.of(ticket));
        when(seatHoldRepository.holdTickets(eq(10L), eq(5L), eq(Set.of(100L)), any(HoldProperties.Policy.class)))
                .thenReturn(HoldOperationResult.limitExceeded(6));

        assertThrows(BadRequestException.class,
                () -> seatHoldService.holdSeats(10L, 5L, Role.ROLE_CLIENT, request));
    }

    @Test
    void holdSeats_salesClosed_throwsBadRequestException() {
        openSession.setScheduled(false);
        SeatHoldRequest request = new SeatHoldRequest( Set.of(100L));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));

        assertThrows(BadRequestException.class,
                () -> seatHoldService.holdSeats(10L, 5L, Role.ROLE_CLIENT, request));
    }

    @Test
    void holdSeats_ticketNotFound_throwsEntityNotFoundException() {
        SeatHoldRequest request = new SeatHoldRequest(Set.of(100L, 101L));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllByIdIn(Set.of(100L, 101L))).thenReturn(List.of(ticket));

        assertThrows(EntityNotFoundException.class,
                () -> seatHoldService.holdSeats(10L, 5L, Role.ROLE_CLIENT, request));
    }

    @Test
    void holdSeats_ticketWrongSession_throwsBadRequestException() {
        ticket.setEventSessionId(999L);
        SeatHoldRequest request = new SeatHoldRequest( Set.of(100L));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllByIdIn(Set.of(100L))).thenReturn(List.of(ticket));

        assertThrows(BadRequestException.class,
                () -> seatHoldService.holdSeats(10L, 5L, Role.ROLE_CLIENT, request));
    }

    @Test
    void holdSeats_ticketNotAvailable_throwsConflictException() {
        ticket.setTicketStatus(TicketStatus.SOLD);
        SeatHoldRequest request = new SeatHoldRequest(Set.of(100L));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(openSession));
        when(ticketRepository.findAllByIdIn(Set.of(100L))).thenReturn(List.of(ticket));

        assertThrows(ConflictException.class,
                () -> seatHoldService.holdSeats(10L, 5L, Role.ROLE_CLIENT, request));
    }

    @Test
    void releaseSeats_delegatesAndMapsHoldState() {
        SeatHoldRequest request = new SeatHoldRequest(Set.of(100L));
        when(seatHoldRepository.releaseTickets(10L, 5L, Set.of(100L)))
                .thenReturn(new UserHoldState(List.of(101L), 45L));

        HoldStateResponse response = seatHoldService.releaseSeats(10L, 5L, request);

        assertEquals(10L, response.sessionId());
        assertEquals(List.of(101L), response.heldTicketIds());
        assertEquals(45L, response.remainingTtlSeconds());
    }
}
