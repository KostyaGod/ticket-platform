package dev.kostya.ticketplatform.order.repositories;

import dev.kostya.ticketplatform.order.config.HoldProperties;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface SeatHoldRepository {

    HoldOperationResult holdTickets(
            Long sessionId,
            Long userId,
            Collection<Long> ticketIds,
            HoldProperties.Policy properties
    );

    UserHoldState releaseTickets(Long sessionId, Long userId, Collection<Long> ticketIds);

    /**
     * Возвращает активные удержания пользователя на сеансе: <br> {@code ticketId -> оставшийся TTL в секундах}.
     */
    UserHoldState findUserHolds(Long sessionId, Long userId);

    /**
     * Атомарно проверяет, что все ticketIds в рамках sessionId удерживаются данным userId.
     * @return Optional.empty() при успехе или ID первого билета, чьё удержание истекло/принадлежит другому.
     */
    Optional<Long> findFirstNotOwnedByUser(Long sessionId, Long userId, Collection<Long> ticketIds);

    /**
     * Пакетно (MGET) возвращает владельцев активных удержаний для билетов сеанса: {@code ticketId -> userId}.
     */
    Map<Long, Long> findHoldOwners(Long sessionId, Collection<Long> ticketIds);
}
