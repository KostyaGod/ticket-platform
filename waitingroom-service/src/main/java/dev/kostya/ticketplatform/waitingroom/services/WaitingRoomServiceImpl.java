package dev.kostya.ticketplatform.waitingroom.services;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ForbiddenException;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.dto.response.WaitingRoomStatusResponse;
import dev.kostya.ticketplatform.waitingroom.enums.QueueType;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class WaitingRoomServiceImpl implements WaitingRoomService {
    private final WaitingRoomProperties properties;
    private final WaitingRoomSessionMetadataService sessionMetadataService;
    private final WaitingRoomRepository waitingRoomRepository;
    private final QueueTokenService queueTokenService;

    @Override
    public WaitingRoomStatusResponse join(Long sessionId, UserPrincipal principal) {
        WaitingRoomSessionInfo session = sessionMetadataService.getRequiredSession(sessionId);
        QueueType queueType = resolveQueueType(principal, session);

        Instant now = Instant.now();
        if (!session.isSalesOpen(now)) {
            throw new BadRequestException("Sales are not open for session " + sessionId);
        }

        if (!properties.isEnabled()) {
            return buildImmediateBypassAdmission(sessionId, principal.getId(), now);
        }

        long admissionTtlMs = properties.getAdmissionTtlSeconds() * 1000L;
        WaitingRoomRepository.JoinResult result = waitingRoomRepository.joinOrAdmit(
                sessionId,
                principal.getId(),
                queueType,
                properties.getMaxActivePerSession(),
                admissionTtlMs,
                now.toEpochMilli()
        );

        if (result.admitted()) {
            Instant admittedUntil = Instant.ofEpochMilli(result.expiresAtMs());
            String token = queueTokenService.generateToken(principal.getId(), sessionId, admittedUntil);
            return WaitingRoomStatusResponse.admitted(admittedUntil, token);
        }

        long etaSeconds = estimateWaitSeconds(result.position(), queueType);
        return WaitingRoomStatusResponse.queued(result.position(), result.queueSize(), etaSeconds);
    }

    @Override
    public WaitingRoomStatusResponse getStatus(Long sessionId, UserPrincipal principal) {
        Optional<WaitingRoomSessionInfo> sessionOpt = sessionMetadataService.resolve(sessionId);
        Instant now = Instant.now();
        if (sessionOpt.isEmpty() || !sessionOpt.get().isSalesOpen(now)) {
            return WaitingRoomStatusResponse.salesClosed();
        }

        WaitingRoomSessionInfo session = sessionOpt.get();
        QueueType queueType = resolveQueueType(principal, session);

        if (!properties.isEnabled()) {
            return buildImmediateBypassAdmission(sessionId, principal.getId(), now);
        }

        WaitingRoomRepository.UserRoomState state = waitingRoomRepository.getStatus(
                sessionId,
                principal.getId(),
                queueType,
                now.toEpochMilli()
        );

        return switch (state.status()) {
            case ADMITTED -> {
                long expiresAtMs = state.expiresAtMs() != null
                        ? state.expiresAtMs()
                        : now.plusSeconds(properties.getAdmissionTtlSeconds()).toEpochMilli();
                Instant admittedUntil = Instant.ofEpochMilli(expiresAtMs);
                String token = queueTokenService.generateToken(
                        principal.getId(),
                        sessionId,
                        admittedUntil
                );
                yield WaitingRoomStatusResponse.admitted(admittedUntil, token);
            }
            case QUEUED -> {
                long position = state.position() != null ? state.position() : 0L;
                yield WaitingRoomStatusResponse.queued(
                        state.position(),
                        state.queueSize(),
                        estimateWaitSeconds(position, queueType)
                );
            }
            case NOT_IN_ROOM -> WaitingRoomStatusResponse.notInRoom();
            case SALES_CLOSED -> WaitingRoomStatusResponse.salesClosed();
        };
    }

    @Override
    public void leave(Long sessionId, UserPrincipal principal) {
        if (!properties.isEnabled()) {
            return;
        }

        waitingRoomRepository.leave(sessionId, principal.getId());
    }

    private QueueType resolveQueueType(
            UserPrincipal principal, WaitingRoomSessionInfo session
    ) {
        if (principal.getRole() == Role.ROLE_CLIENT) {
            return QueueType.CLIENT;
        }

        if (principal.canPerformOnVenue(
                session.organizationId(), session.venueId(), Permission.ORDER_SELL
        )) {
            return QueueType.CASHIER;
        }

        throw new ForbiddenException(
                "Missing permission " + Permission.ORDER_SELL + " for venue " + session.venueId()
        );
    }

    private WaitingRoomStatusResponse buildImmediateBypassAdmission(
            Long sessionId, Long userId, Instant now
    ) {
        Instant admittedUntil = now.plusSeconds(properties.getAdmissionTtlSeconds());
        String token = queueTokenService.generateToken(userId, sessionId, admittedUntil);
        return WaitingRoomStatusResponse.admitted(admittedUntil, token);
    }

    private long estimateWaitSeconds(long position, QueueType queueType) {
        if (position <= 0) return 0;

        int cashierPercent = properties.getCashierQuotaPercent();
        int rawSharePercent = queueType == QueueType.CASHIER
                ? cashierPercent : (100 - cashierPercent);
        int effectiveSharePercent = Math.max(1, rawSharePercent);

        double effectiveCapacity = Math.max(
                1.0,
                properties.getMaxActivePerSession() * (effectiveSharePercent / 100.0)
        );

        long estimated = (long) Math.ceil(( position / effectiveCapacity )
                * properties.getAdmissionTtlSeconds());
        return Math.max(1L, estimated);
    }
}
