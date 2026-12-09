package dev.kostya.ticketplatform.auth.events;

import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.common.config.AsyncConfig;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "spring", matchIfMissing = true)
public class SpringInfrastructureScopeListener {
    private final ScopeRepository scopeRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onVenueDeleted(InfrastructureEntityDeletedEvent event) {
        if (event.entityType() != InfrastructureEntityType.VENUE) {
            return;
        }

        List<Long> affectedUsers = scopeRepository.findDistinctActiveUserIdsByVenueId(event.entityId());
        if (affectedUsers.isEmpty()) {
            return;
        }

        scopeRepository.softDeleteActiveByVenueId(
                event.entityId(),
                event.deletionOperationId(),
                event.occurredAt()
        );
        eventPublisher.publishEvent(new OrganizationUsersAccessChangedEvent(affectedUsers));
        log.info("Revoked scopes for deleted venue {}, affected users: {}",
                event.entityId(), affectedUsers.size());
    }

    // Реагирует на каскадное восстановление площадки: возвращает удалённые вместе с ней пропуска и сбрасывает кэш
    @Async(AsyncConfig.DOMAIN_EVENT_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onVenueRestored(InfrastructureEntityRestoredEvent event) {
        if (event.entityType() != InfrastructureEntityType.VENUE
                || event.deletionOperationId() == null) {
            return;
        }

        List<Long> affectedUsers = scopeRepository
                .findDistinctUserIdsByVenueIdAndDeletionOperationId(
                        event.entityId(),
                        event.deletionOperationId()
                );
        if (affectedUsers.isEmpty()) {
            return;
        }
        scopeRepository.restoreByVenueIdAndOperationId(
                event.entityId(),
                event.deletionOperationId(),
                event.occurredAt()
        );
        eventPublisher.publishEvent(new OrganizationUsersAccessChangedEvent(affectedUsers));
        log.info("Restored scopes for venue {}, affected users: {}",
                event.entityId(), affectedUsers.size());
    }
}
