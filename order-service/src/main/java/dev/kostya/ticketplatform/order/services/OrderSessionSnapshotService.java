package dev.kostya.ticketplatform.order.services;


import dev.kostya.ticketplatform.common.events.session.EventSessionUpdatedEvent;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderSessionSnapshotService {
    private final SessionSnapshotRepository snapshotRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleSessionUpdated(EventSessionUpdatedEvent event) {
        snapshotRepository.findById( event.eventSessionId() ).ifPresentOrElse(
                snapshot -> {
                    if (snapshot.getSyncedAt() != null
                            && event.occurredAt() != null
                            && event.occurredAt().isBefore( snapshot.getSyncedAt() )) {
                        log.debug("Ignoring stale EventSessionUpdatedEvent {} for session {}",
                                event.eventId(), event.eventSessionId());
                        return;
                    }

                    snapshot.applyUpdate( event );
                    snapshotRepository.save( snapshot );
                },
                () -> {
                    log.debug("No OrderSessionSnapshot for session {}, skipping update",
                            event.eventSessionId());
                }
        );
    }
}
