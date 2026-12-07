package dev.kostya.ticketplatform.common.dto.base;

import dev.kostya.ticketplatform.common.entity.BaseAuditEntity;

import java.time.Instant;

public record EntityAuditMetadata<T extends BaseAuditEntity>(
        Instant createdAt,
        Instant updatedAt
) {
    public EntityAuditMetadata(T entity) {
        this(
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
