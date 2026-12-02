package dev.kostya.ticketplatform.common.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@MappedSuperclass
@NoArgsConstructor
public abstract class AbstractSyncEntity {

    @Column(name = "synced_at", nullable = false)
    protected Instant syncedAt = Instant.now();
}
