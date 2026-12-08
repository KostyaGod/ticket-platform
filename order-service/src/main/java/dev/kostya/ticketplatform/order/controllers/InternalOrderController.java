package dev.kostya.ticketplatform.order.controllers;

import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import dev.kostya.ticketplatform.order.repositories.SessionSnapshotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/internal/order")
@RequiredArgsConstructor
public class InternalOrderController {
    private final SessionSnapshotRepository sessionSnapshotRepository;

    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<OrderSessionSnapshotDto> getSessionSnapshot(@PathVariable Long sessionId) {
        return sessionSnapshotRepository.findById(sessionId)
                .map(this::toDto)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private OrderSessionSnapshotDto toDto(OrderSessionSnapshot snapshot) {
        return new OrderSessionSnapshotDto(
                snapshot.getId(),
                snapshot.getOrganizationId(),
                snapshot.getVenueId(),
                snapshot.isScheduled(),
                snapshot.getSalesStartAt(),
                snapshot.getSalesEndAt(),
                snapshot.getSyncedAt() != null ? snapshot.getSyncedAt() : Instant.EPOCH
        );
    }

    public record OrderSessionSnapshotDto(
            Long sessionId,
            Long organizationId,
            Long venueId,
            boolean scheduled,
            Instant salesStartAt,
            Instant salesEndAt,
            Instant syncedAt
    ) {
    }
}