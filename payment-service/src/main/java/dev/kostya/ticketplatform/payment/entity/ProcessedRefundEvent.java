package dev.kostya.ticketplatform.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "processed_refund_events")
@Getter
@NoArgsConstructor
public class ProcessedRefundEvent {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private Long orderId;

    @Column(nullable = false, updatable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    public ProcessedRefundEvent(UUID eventId, Long orderId, BigDecimal amount) {
        this.eventId = eventId;
        this.orderId = orderId;
        this.amount = amount;
        this.processedAt = Instant.now();
    }
}
