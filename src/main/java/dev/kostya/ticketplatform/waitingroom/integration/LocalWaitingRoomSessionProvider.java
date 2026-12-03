package dev.kostya.ticketplatform.waitingroom.integration;

import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import dev.kostya.ticketplatform.waitingroom.integration.dto.WaitingRoomSessionInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class LocalWaitingRoomSessionProvider implements WaitingRoomSessionProvider {
    private final SessionSnapshotRepository sessionSnapshotRepository;

    @Override
    public Optional<WaitingRoomSessionInfo> findSession(Long sessionId) {
        return sessionSnapshotRepository.findById(sessionId)
                .map( this::toSessionInfo );
    }

    private WaitingRoomSessionInfo toSessionInfo(OrderSessionSnapshot snapshot) {
        return new WaitingRoomSessionInfo(
                snapshot.getId(),
                snapshot.getOrganizationId(),
                snapshot.getVenueId(),
                snapshot.isScheduled(),
                snapshot.getSalesStartAt(),
                snapshot.getSalesEndAt(),
                snapshot.getSyncedAt() != null
                        ? snapshot.getSyncedAt()
                        : Instant.EPOCH
        );
    }
}
