package dev.kostya.ticketplatform.order.repositories;

import dev.kostya.ticketplatform.order.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    boolean existsByEventSessionId(Long eventSessionId);

    List<Ticket> findAllByEventSessionIdOrderByRowNumberAscSeatNumberAsc(Long sessionId);

    List<Ticket> findAllByIdIn(Collection<Long> ids);
}
