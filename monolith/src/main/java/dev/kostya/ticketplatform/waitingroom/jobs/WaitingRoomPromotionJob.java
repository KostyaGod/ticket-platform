package dev.kostya.ticketplatform.waitingroom.jobs;

import dev.kostya.ticketplatform.waitingroom.config.WaitingRoomProperties;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import dev.kostya.ticketplatform.waitingroom.repositories.WaitingRoomRepository;
import dev.kostya.ticketplatform.waitingroom.services.WaitingRoomSessionMetadataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class WaitingRoomPromotionJob {
    private final WaitingRoomProperties properties;
    private final WaitingRoomRepository waitingRoomRepository;
    private final WaitingRoomSessionMetadataService waitingRoomSessionMetadataService;

    @Scheduled(fixedDelayString = "${booking.waiting-room.promotion-interval-ms:1500}")
    public void promoteActiveSessions() {
        if (!properties.isEnabled()) {
            return;
        }

        Set<Long> activeSessions = waitingRoomRepository.getActiveSessionIds();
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
                log.debug("Promoted {} user(s) into active waiting room for session {}", promoted, sessionId);
            }
        } catch (Exception ex) {
            log.error("Failed to process waiting room promotion for session {}: {}",
                    sessionId, ex.getMessage(), ex);
        }
    }
}
