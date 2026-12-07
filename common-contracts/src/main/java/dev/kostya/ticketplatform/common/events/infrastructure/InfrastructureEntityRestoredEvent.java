package dev.kostya.ticketplatform.common.events.infrastructure;

import dev.kostya.ticketplatform.common.events.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record InfrastructureEntityRestoredEvent(
        UUID eventId,
        InfrastructureEntityType entityType,
        Long entityId,
        UUID deletionOperationId,
        Instant occurredAt
) implements DomainEvent {

    public static InfrastructureEntityRestoredEvent of(
            InfrastructureEntityType type,
            Long entityId,
            UUID operationId
    ) {
        return new InfrastructureEntityRestoredEvent(
                UUID.randomUUID(),
                type,
                entityId,
                operationId,
                Instant.now()
        );
    }
}