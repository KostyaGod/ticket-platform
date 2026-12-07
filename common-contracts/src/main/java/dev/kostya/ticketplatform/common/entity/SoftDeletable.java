package dev.kostya.ticketplatform.common.entity;

import java.util.UUID;

public interface SoftDeletable {
    boolean isDeleted();
    void markDeleted(UUID operationId);
    UUID markDeleted();
    UUID restore();
}
