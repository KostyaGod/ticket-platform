package dev.kostya.ticketplatform.waitingroom.jobs;

import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import dev.kostya.ticketplatform.waitingroom.services.WaitingRoomSessionMetadataService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Component
public class WaitingRoomPromotionJob {
    private final WaitingRoomProperties properties;
    private final WaitingRoomRepository waitingRoomRepository;
    private final WaitingRoomSessionMetadataService waitingRoomSessionMetadataService;
    private final AtomicInteger activeSessionsGauge = new AtomicInteger(0);
    private final Counter promotedUsersCounter;

    public WaitingRoomPromotionJob(
            WaitingRoomProperties properties,
            WaitingRoomRepository waitingRoomRepository,
            WaitingRoomSessionMetadataService waitingRoomSessionMetadataService,
            MeterRegistry meterRegistry
    ) {
        this.properties = properties;
        this.waitingRoomRepository = waitingRoomRepository;
        this.waitingRoomSessionMetadataService = waitingRoomSessionMetadataService;
        Gauge.builder("ticketplatform.waitingroom.active.sessions", activeSessionsGauge, AtomicInteger::get)
                .description("Current number of sessions with active waiting room queues")
                .register(meterRegistry);
        this.promotedUsersCounter = Counter.builder("ticketplatform.waitingroom.promoted")
                .description("Total number of users promoted from waiting room queues to active slots")
                .register(meterRegistry);

    }

    @Scheduled(fixedDelayString = "${booking.waiting-room.promotion-interval-ms:1500}")
    public void promoteActiveSessions() {
        if (!properties.isEnabled()) {
            activeSessionsGauge.set(0);
            return;
        }

        Set<Long> activeSessions = waitingRoomRepository.getActiveSessionIds();
        activeSessionsGauge.set(activeSessions.size());
        if (activeSessions.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        long nowMs = now.toEpochMilli();
        long admissionTtlMs = properties.getAdmissionTtlSeconds() * 1000L;
        for (Long sessionId : activeSessions) {
            processSession(sessionId, now, nowMs, admissionTtlMs);
        }
    }

    private void processSession(Long sessionId, Instant now, long nowMs, long admissionTtlMs) {
        try {
            Optional<WaitingRoomSessionInfo> sessionOpt = waitingRoomSessionMetadataService.resolve(sessionId);
            if (sessionOpt.isEmpty() || !sessionOpt.get().isSalesOpen(now)) {
                waitingRoomRepository.closeSession(sessionId);
                log.info("Closed waiting room for session {} during promotion sweep because sales are closed",
                        sessionId);
                return;
            }

            int promoted = waitingRoomRepository.promoteBatch(
                    sessionId,
                    properties.getMaxActivePerSession(),
                    properties.getCashierQuotaPercent(),
                    admissionTtlMs,
                    nowMs
            );
            if (promoted > 0) {
                promotedUsersCounter.increment(promoted);
                log.debug("Promoted {} user(s) into active waiting room for session {}", promoted, sessionId);
            }
        } catch (Exception ex) {
            log.error("Failed to process waiting room promotion for session {}: {}",
                    sessionId, ex.getMessage(), ex);
        }
    }
}
