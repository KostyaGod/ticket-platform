package dev.kostya.ticketplatform.order.repositories;

import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionSnapshotRepository extends JpaRepository<OrderSessionSnapshot, Long> {
}
