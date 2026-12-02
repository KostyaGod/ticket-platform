package dev.kostya.ticketplatform.order.access;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.order.config.HoldProperties;

public interface RoomAccessValidator {
    /**
     * Проверяет, имеет ли пользователь активный допуск в комнату выбора мест (Waiting Room).
     * При отсутствии допуска выбрасывает ForbiddenException (403).
     */
    void validateAccess(Long sessionId, Long userId, Role role);
}
