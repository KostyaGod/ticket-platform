package dev.kostya.ticketplatform.order.access;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.order.config.HoldProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

public class AllowAllRoomAccessValidator implements RoomAccessValidator {

    @Override
    public void validateAccess(Long sessionId, Long userId, Role role) {
    }
}
