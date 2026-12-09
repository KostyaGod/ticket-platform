package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.AccessScope;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.dto.response.WaitingRoomStatusResponse;
import dev.kostya.ticketplatform.waitingroom.enums.QueueType;
import dev.kostya.ticketplatform.waitingroom.enums.WaitingRoomStatus;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WaitingRoomServiceImplTest {

    @Spy
    private WaitingRoomProperties properties = new WaitingRoomProperties();
    @Mock
    private WaitingRoomSessionMetadataService sessionMetadataService;
    @Mock
    private WaitingRoomRepository waitingRoomRepository;
    @Mock
    private QueueTokenService queueTokenService;

    @InjectMocks
    private WaitingRoomServiceImpl service;

    private WaitingRoomSessionInfo openSession;
    private UserPrincipal client;
    private UserPrincipal venueCashier;

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
        properties.setMaxActivePerSession(200);
        properties.setAdmissionTtlSeconds(600);
        properties.setCashierQuotaPercent(50);

        Instant now = Instant.now();
        openSession = new WaitingRoomSessionInfo(
                10L, 100L, 200L, true,
                now.minus(1, ChronoUnit.HOURS),
                now.plus(1, ChronoUnit.HOURS),
                now
        );
        client = new UserPrincipal(5L, Role.ROLE_CLIENT);
        venueCashier = new UserPrincipal(
                7L,
                Role.ROLE_STAFF,
                List.of(new AccessScope(100L, 200L, ScopedRole.CASHIER))
        );
    }

    @Test
    void join_clientAdmittedImmediately_returnsTokenAndAdmittedStatus() {
        long expiresAtMs = Instant.now().plusSeconds(600).toEpochMilli();
        when(sessionMetadataService.getRequiredSession(10L)).thenReturn(openSession);
        when(waitingRoomRepository.joinOrAdmit(eq(10L), eq(5L), eq(QueueType.CLIENT), eq(200), eq(600_000L), anyLong()))
                .thenReturn(new WaitingRoomRepository.JoinResult(true, expiresAtMs, 0, 0));
        when(queueTokenService.generateToken(5L, 10L, Instant.ofEpochMilli(expiresAtMs)))
                .thenReturn("jwt-queue-token");

        WaitingRoomStatusResponse response = service.join(10L, client);

        assertEquals(WaitingRoomStatus.ADMITTED, response.status());
        assertEquals("jwt-queue-token", response.queueToken());
        assertEquals(Instant.ofEpochMilli(expiresAtMs), response.admittedUntil());
        assertEquals(0L, response.estimatedWaitSeconds());
    }

    @Test
    void join_cashierQueued_usesCashierQueueAndCalculatesEta() {
        when(sessionMetadataService.getRequiredSession(10L)).thenReturn(openSession);
        when(waitingRoomRepository.joinOrAdmit(eq(10L), eq(7L), eq(QueueType.CASHIER), eq(200), eq(600_000L), anyLong()))
                .thenReturn(new WaitingRoomRepository.JoinResult(false, 0, 10, 25));

        WaitingRoomStatusResponse response = service.join(10L, venueCashier);

        assertEquals(WaitingRoomStatus.QUEUED, response.status());
        assertEquals(10L, response.position());
        assertEquals(25L, response.queueSize());
        assertEquals(60L, response.estimatedWaitSeconds());
        assertNull(response.queueToken());
    }

    @Test
    void join_cashierFromAnotherVenue_throwsForbiddenException() {
        UserPrincipal otherVenueCashier = new UserPrincipal(
                8L,
                Role.ROLE_STAFF,
                List.of(new AccessScope(100L, 999L, ScopedRole.CASHIER))
        );
        when(sessionMetadataService.getRequiredSession(10L)).thenReturn(openSession);

        assertThrows(ForbiddenException.class, () -> service.join(10L, otherVenueCashier));
        verifyNoInteractions(waitingRoomRepository, queueTokenService);
    }

    @Test
    void join_salesNotOpen_throwsBadRequestException() {
        Instant now = Instant.now();
        WaitingRoomSessionInfo futureSession = new WaitingRoomSessionInfo(
                10L, 100L, 200L, true,
                now.plus(1, ChronoUnit.HOURS),
                now.plus(2, ChronoUnit.HOURS),
                now
        );
        when(sessionMetadataService.getRequiredSession(10L)).thenReturn(futureSession);

        assertThrows(BadRequestException.class, () -> service.join(10L, client));
        verifyNoInteractions(waitingRoomRepository, queueTokenService);
    }

    @Test
    void join_waitingRoomDisabled_returnsImmediateAdmissionWithoutRedis() {
        properties.setEnabled(false);
        when(sessionMetadataService.getRequiredSession(10L)).thenReturn(openSession);
        when(queueTokenService.generateToken(eq(5L), eq(10L), any(Instant.class)))
                .thenReturn("bypass-token");

        WaitingRoomStatusResponse response = service.join(10L, client);

        assertEquals(WaitingRoomStatus.ADMITTED, response.status());
        assertEquals("bypass-token", response.queueToken());
        verifyNoInteractions(waitingRoomRepository);
    }

    @Test
    void getStatus_sessionMissingOrSalesClosed_returnsSalesClosed() {
        when(sessionMetadataService.resolve(10L)).thenReturn(Optional.empty());

        WaitingRoomStatusResponse response = service.getStatus(10L, client);

        assertEquals(WaitingRoomStatus.SALES_CLOSED, response.status());
        verifyNoInteractions(waitingRoomRepository, queueTokenService);
    }

    @Test
    void getStatus_admittedInRedis_issuesQueueToken() {
        long expiresAtMs = Instant.now().plusSeconds(300).toEpochMilli();
        when(sessionMetadataService.resolve(10L)).thenReturn(Optional.of(openSession));
        when(waitingRoomRepository.getStatus(eq(10L), eq(5L), eq(QueueType.CLIENT), anyLong()))
                .thenReturn(new WaitingRoomRepository.UserRoomState(WaitingRoomStatus.ADMITTED, null, null, expiresAtMs));
        when(queueTokenService.generateToken(5L, 10L, Instant.ofEpochMilli(expiresAtMs)))
                .thenReturn("promoted-token");

        WaitingRoomStatusResponse response = service.getStatus(10L, client);

        assertEquals(WaitingRoomStatus.ADMITTED, response.status());
        assertEquals("promoted-token", response.queueToken());
    }

    @Test
    void getStatus_queued_returnsCalculatedEstimatedWaitSeconds() {
        when(sessionMetadataService.resolve(10L)).thenReturn(Optional.of(openSession));
        when(waitingRoomRepository.getStatus(eq(10L), eq(7L), eq(QueueType.CASHIER), anyLong()))
                .thenReturn(new WaitingRoomRepository.UserRoomState(WaitingRoomStatus.QUEUED, 10L, 25L, null));

        WaitingRoomStatusResponse response = service.getStatus(10L, venueCashier);

        assertEquals(WaitingRoomStatus.QUEUED, response.status());
        assertEquals(10L, response.position());
        assertEquals(25L, response.queueSize());
        assertEquals(60L, response.estimatedWaitSeconds());
        verifyNoInteractions(queueTokenService);
    }

    @Test
    void getStatus_notInRoom_returnsNotInRoom() {
        when(sessionMetadataService.resolve(10L)).thenReturn(Optional.of(openSession));
        when(waitingRoomRepository.getStatus(eq(10L), eq(5L), eq(QueueType.CLIENT), anyLong()))
                .thenReturn(new WaitingRoomRepository.UserRoomState(WaitingRoomStatus.NOT_IN_ROOM, null, null, null));

        WaitingRoomStatusResponse response = service.getStatus(10L, client);

        assertEquals(WaitingRoomStatus.NOT_IN_ROOM, response.status());
        verifyNoInteractions(queueTokenService);
    }

    @Test
    void leave_whenEnabled_delegatesToRepository() {
        service.leave(10L, client);
        verify(waitingRoomRepository).leave(10L, 5L);
    }

    @Test
    void leave_whenDisabled_doesNothing() {
        properties.setEnabled(false);
        service.leave(10L, client);
        verifyNoInteractions(waitingRoomRepository);
    }
}