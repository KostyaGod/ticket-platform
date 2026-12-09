package dev.kostya.ticketplatform.payment.repositories;

import dev.kostya.ticketplatform.payment.entity.ProcessedRefundEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedRefundEventRepository extends JpaRepository<ProcessedRefundEvent, UUID> {
}
