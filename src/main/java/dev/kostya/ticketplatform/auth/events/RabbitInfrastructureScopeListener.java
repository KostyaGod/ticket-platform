package dev.kostya.ticketplatform.auth.events;

import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.common.config.RabbitConfig;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityDeletedEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityRestoredEvent;
import dev.kostya.ticketplatform.common.events.infrastructure.InfrastructureEntityType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.messaging.transport", havingValue = "rabbit")
@RabbitListener(queues = RabbitConfig.AUTH_INFRA_QUEUE)
public class RabbitInfrastructureScopeListener {
    private final ScopeRepository scopeRepository;
    private final ApplicationEventPublisher eventPublisher;

    @RabbitHandler
    @Transactional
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
        log.info("Revoked scopes via RabbitMQ for deleted venue {}, affected users: {}",
                event.entityId(), affectedUsers.size());
    }

    @RabbitHandler
    @Transactional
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
        log.info("Restored scopes via RabbitMQ for venue {}, affected users: {}",
                event.entityId(), affectedUsers.size());
    }
}
