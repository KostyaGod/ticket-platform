package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import dev.kostya.ticketplatform.order.dto.request.TicketGenerateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.SeatMapItemResponse;
import dev.kostya.ticketplatform.order.dto.response.SessionSeatMapResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketDetailsResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketGenerationResponse;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;
import dev.kostya.ticketplatform.order.enums.TicketStatus;
import dev.kostya.ticketplatform.order.integration.HallSeatProvider;
import dev.kostya.ticketplatform.order.integration.SessionDataProvider;
import dev.kostya.ticketplatform.order.integration.dto.HallSeatDto;
import dev.kostya.ticketplatform.order.integration.dto.SessionInfoDto;
import dev.kostya.ticketplatform.order.mapper.TicketMapper;
import dev.kostya.ticketplatform.order.repositories.SeatHoldRepository;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import dev.kostya.ticketplatform.order.repositories.TicketRepository;
import dev.kostya.ticketplatform.order.repositories.UserHoldState;
import dev.kostya.ticketplatform.order.websocket.SeatMapBroadcaster;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {

    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private SeatHoldRepository seatHoldRepository;
    @Mock
    private SessionSnapshotRepository sessionSnapshotRepository;
    @Mock
    private HallSeatProvider hallSeatProvider;
    @Mock
    private SessionDataProvider sessionDataProvider;
    @Mock
    private TicketMapper ticketMapper;
    @Mock
    private AccessGuard accessGuard;
    @Mock
    private SeatMapBroadcaster seatMapBroadcaster;

    @InjectMocks
    private TicketServiceImpl ticketService;

    @Test
    @SuppressWarnings("unchecked")
    void generateForSession_success_appliesNormalizedSurchargesAndSavesSnapshotAndTickets() {
        SessionInfoDto sessionInfo = new SessionInfoDto(
                10L, 1L, 2L, 3L, "Concert", "Arena", "Main Hall",
                true, Instant.now(), Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200)
        );
        List<HallSeatDto> seats = List.of(
                new HallSeatDto(101L, 1, 1, "STANDARD"),
                new HallSeatDto(102L, 1, 2, "VIP")
        );
        TicketGenerateRequest request = new TicketGenerateRequest(
                new BigDecimal("1000.00"),
                Map.of("  vip ", new BigDecimal("500.00"))
        );

        when(ticketRepository.existsByEventSessionId(10L)).thenReturn(false);
        when(sessionDataProvider.getRequiredSession(10L)).thenReturn(sessionInfo);
        when(hallSeatProvider.getActiveSeatsByHallId(3L)).thenReturn(seats);

        TicketGenerationResponse response = ticketService.generateForSession(10L, request);

        assertEquals(10L, response.eventSessionId());
        assertEquals(2, response.generatedCount());
        assertEquals(new BigDecimal("1000.00"), response.minPrice());
        assertEquals(new BigDecimal("1500.00"), response.maxPrice());

        verify(sessionSnapshotRepository).save(any(OrderSessionSnapshot.class));
        ArgumentCaptor<List<Ticket>> captor = ArgumentCaptor.forClass(List.class);
        verify(ticketRepository).saveAll(captor.capture());
        assertEquals(2, captor.getValue().size());
        assertEquals(new BigDecimal("1000.00"), captor.getValue().get(0).getPrice());
        assertEquals(new BigDecimal("1500.00"), captor.getValue().get(1).getPrice());
    }

    @Test
    void generateForSession_alreadyGenerated_throwsConflictException() {
        SessionInfoDto sessionInfo = new SessionInfoDto(
                10L, 1L, 2L, 3L, "Concert", "Arena", "Main Hall",
                false, Instant.now(), Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200)
        );
        when(ticketRepository.existsByEventSessionId(10L)).thenReturn(true);
        when(sessionDataProvider.getRequiredSession(10L)).thenReturn(sessionInfo);

        assertThrows(ConflictException.class,
                () -> ticketService.generateForSession(
                        10L,
                        new TicketGenerateRequest(
                                new BigDecimal("100.00"),
                                Map.of()
                        )
                ));
    }

    @Test
    void generateForSession_unscheduledSession_throwsBadRequestException() {
        SessionInfoDto sessionInfo = new SessionInfoDto(
                10L, 1L, 2L, 3L, "Concert", "Arena", "Main Hall",
                false, Instant.now(), Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200)
        );
        when(ticketRepository.existsByEventSessionId(10L)).thenReturn(false);
        when(sessionDataProvider.getRequiredSession(10L)).thenReturn(sessionInfo);

        assertThrows(BadRequestException.class,
                () -> ticketService.generateForSession(10L, new TicketGenerateRequest(new BigDecimal("100.00"), Map.of())));
    }

    @Test
    void generateForSession_emptyHall_throwsBadRequestException() {
        SessionInfoDto sessionInfo = new SessionInfoDto(
                10L, 1L, 2L, 3L, "Concert", "Arena", "Main Hall",
                true, Instant.now(), Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200)
        );
        when(ticketRepository.existsByEventSessionId(10L)).thenReturn(false);
        when(sessionDataProvider.getRequiredSession(10L)).thenReturn(sessionInfo);
        when(hallSeatProvider.getActiveSeatsByHallId(3L)).thenReturn(List.of());

        assertThrows(BadRequestException.class,
                () -> ticketService.generateForSession(10L, new TicketGenerateRequest(new BigDecimal("100.00"), Map.of())));
    }

    @Test
    void updatePrice_soldOrReservedTicket_throwsConflictException() {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setTicketStatus(TicketStatus.SOLD);
        ticket.setEventSessionId(10L);

        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setOrganizationId(1L);
        snapshot.setVenueId(2L);

        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));

        assertThrows(ConflictException.class,
                () -> ticketService.updatePrice(1L, new TicketPriceUpdateRequest(new BigDecimal("2000.00"))));
    }

    @Test
    void updateStatus_disallowedTargetStatus_throwsBadRequestException() {
        assertThrows(BadRequestException.class,
                () -> ticketService.updateStatus(1L, new TicketStatusUpdateRequest(TicketStatus.SOLD)));

        verifyNoInteractions(ticketRepository);
    }

    @Test
    void updateStatus_availableTicketToBlocked_success() {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setTicketStatus(TicketStatus.AVAILABLE);
        ticket.setEventSessionId(10L);
        TicketStatusUpdateRequest request = new TicketStatusUpdateRequest(TicketStatus.BLOCKED);
        TicketDetailsResponse expected = new TicketDetailsResponse(
                1L, 10L, 100L, 1, 1, "STANDARD", new BigDecimal("500.00"), TicketStatus.BLOCKED, null
        );
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setOrganizationId(1L);
        snapshot.setVenueId(2L);

        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));
        when(ticketMapper.toResponse(ticket)).thenReturn(expected);

        assertSame(expected, ticketService.updateStatus(1L, request));
        verify(ticketMapper).updateEntityFromDto(request, ticket);
        verify(seatMapBroadcaster).broadcastSingle(10L, 1L, SeatMapItemStatus.BLOCKED, null);
    }

    @Test
    void updatePrice_notFound_throwsEntityNotFoundException() {
        when(ticketRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> ticketService.updatePrice(99L, new TicketPriceUpdateRequest(new BigDecimal("500.00"))));
    }

    @Test
    void updatePrice_heldTicket_throwsConflictException() {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setTicketStatus(TicketStatus.AVAILABLE);
        ticket.setEventSessionId(10L);

        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setOrganizationId(1L);
        snapshot.setVenueId(2L);

        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));
        when(seatHoldRepository.findHoldOwners(10L, List.of(1L))).thenReturn(Map.of(1L, 50L));

        assertThrows(ConflictException.class,
                () -> ticketService.updatePrice(1L, new TicketPriceUpdateRequest(new BigDecimal("2000.00"))));
        verifyNoInteractions(ticketMapper);
    }

    @Test
    void updateStatus_heldTicket_throwsConflictException() {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setTicketStatus(TicketStatus.AVAILABLE);
        ticket.setEventSessionId(10L);

        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setOrganizationId(1L);
        snapshot.setVenueId(2L);

        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));
        when(seatHoldRepository.findHoldOwners(10L, List.of(1L))).thenReturn(Map.of(1L, 50L));

        assertThrows(ConflictException.class,
                () -> ticketService.updateStatus(1L, new TicketStatusUpdateRequest(TicketStatus.BLOCKED)));
        verifyNoInteractions(ticketMapper, seatMapBroadcaster);
    }

    @Test
    void getSeatMap_resolvesAllSeatMapStatusesAndRemainingTtl() {
        Ticket tAvailable = ticket(1L, TicketStatus.AVAILABLE);
        Ticket tHeldByMe = ticket(2L, TicketStatus.AVAILABLE);
        Ticket tHeldByOther = ticket(3L, TicketStatus.AVAILABLE);
        Ticket tReserved = ticket(4L, TicketStatus.RESERVED);
        Ticket tSold = ticket(5L, TicketStatus.SOLD);
        Ticket tBlocked = ticket(6L, TicketStatus.BLOCKED);

        when(ticketRepository.findAllByEventSessionIdOrderByRowNumberAscSeatNumberAsc(10L))
                .thenReturn(List.of(tAvailable, tHeldByMe, tHeldByOther, tReserved, tSold, tBlocked));
        when(seatHoldRepository.findHoldOwners(10L, List.of(1L, 2L, 3L)))
                .thenReturn(Map.of(2L, 50L, 3L, 99L));
        when(seatHoldRepository.findUserHolds(10L, 50L))
                .thenReturn(new UserHoldState(List.of(2L), 75L));

        when(ticketMapper.toResponse(any(Ticket.class), any(SeatMapItemStatus.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            SeatMapItemStatus st = inv.getArgument(1);
            return new SeatMapItemResponse(t.getId(), t.getSeatId(), 1, 1, "STANDARD", BigDecimal.TEN, st);
        });

        SessionSeatMapResponse map = ticketService.getSeatMap(10L, 50L);

        assertEquals(75L, map.myHoldRemainingTtlSeconds());
        assertEquals(SeatMapItemStatus.AVAILABLE, map.seats().get(0).status());
        assertEquals(SeatMapItemStatus.HELD_BY_ME, map.seats().get(1).status());
        assertEquals(SeatMapItemStatus.HELD, map.seats().get(2).status());
        assertEquals(SeatMapItemStatus.HELD, map.seats().get(3).status());
        assertEquals(SeatMapItemStatus.SOLD, map.seats().get(4).status());
        assertEquals(SeatMapItemStatus.BLOCKED, map.seats().get(5).status());
    }

    private Ticket ticket(Long id, TicketStatus status) {
        Ticket t = new Ticket();
        t.setId(id);
        t.setSeatId(id * 10);
        t.setTicketStatus(status);
        return t;
    }

    @Test
    void getAdminSeatMap_authorizedForVenue_returnsSeatMapWithoutPersonalHolds() {
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(10L);
        snapshot.setOrganizationId(100L);
        snapshot.setVenueId(200L);

        Ticket tAvailable = ticket(1L, TicketStatus.AVAILABLE);
        Ticket tHeld = ticket(2L, TicketStatus.AVAILABLE);

        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));
        when(ticketRepository.findAllByEventSessionIdOrderByRowNumberAscSeatNumberAsc(10L))
                .thenReturn(List.of(tAvailable, tHeld));
        when(seatHoldRepository.findHoldOwners(10L, List.of(1L, 2L)))
                .thenReturn(Map.of(2L, 50L));
        when(ticketMapper.toResponse(any(Ticket.class), any(SeatMapItemStatus.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            SeatMapItemStatus st = inv.getArgument(1);
            return new SeatMapItemResponse(t.getId(), t.getSeatId(), 1, 1, "STANDARD", BigDecimal.TEN, st);
        });

        SessionSeatMapResponse map = ticketService.getAdminSeatMap(10L);

        verify(accessGuard).requireVenuePermission(100L, 200L, Permission.TICKET_READ);
        assertEquals(0L, map.myHoldRemainingTtlSeconds());
        assertEquals(SeatMapItemStatus.AVAILABLE, map.seats().get(0).status());
        assertEquals(SeatMapItemStatus.HELD, map.seats().get(1).status());
        verify(seatHoldRepository, never()).findUserHolds(anyLong(), anyLong());
    }

    @Test
    void getAdminSeatMap_missingSnapshot_throwsEntityNotFoundException() {
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> ticketService.getAdminSeatMap(10L));
        verifyNoInteractions(accessGuard, ticketRepository, seatHoldRepository);
    }

    @Test
    void getAdminSeatMap_forbiddenForVenue_throwsForbiddenException() {
        OrderSessionSnapshot snapshot = new OrderSessionSnapshot();
        snapshot.setId(10L);
        snapshot.setOrganizationId(100L);
        snapshot.setVenueId(200L);
        when(sessionSnapshotRepository.findById(10L)).thenReturn(Optional.of(snapshot));
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireVenuePermission(100L, 200L, Permission.TICKET_READ);

        assertThrows(ForbiddenException.class, () -> ticketService.getAdminSeatMap(10L));
        verifyNoInteractions(ticketRepository, seatHoldRepository);
    }

    @Test
    void generateForSession_forbiddenForVenue_throwsForbiddenException() {
        SessionInfoDto sessionInfo = new SessionInfoDto(
                10L, 1L, 2L, 3L, "Concert", "Arena", "Main Hall",
                true, Instant.now(), Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200)
        );
        when(sessionDataProvider.getRequiredSession(10L)).thenReturn(sessionInfo);
        doThrow(new ForbiddenException("Missing permission"))
                .when(accessGuard).requireVenuePermission(1L, 2L, Permission.TICKET_WRITE);

        assertThrows(ForbiddenException.class,
                () -> ticketService.generateForSession(10L, new TicketGenerateRequest(new BigDecimal("100.00"), Map.of())));
        verifyNoInteractions(ticketRepository, hallSeatProvider, sessionSnapshotRepository);
    }
}
