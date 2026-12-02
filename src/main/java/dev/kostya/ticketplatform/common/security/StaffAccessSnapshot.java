package dev.kostya.ticketplatform.common.security;

import dev.kostya.ticketplatform.common.enums.Role;

import java.util.List;

// Снимок прав сотрудника, который кэшируется в Redis по ключу auth:access:{userId}
public record StaffAccessSnapshot(
        Long userId,
        Role role,
        boolean active,
        List<AccessScope> scopes
) {
    // Нужна ли роль?
    public static StaffAccessSnapshot inactive(Long userId, Role role) {
        return new StaffAccessSnapshot(
                userId, role, false, List.of()
        );
//        return new StaffAccessSnapshot(
//                userId, null, false, List.of()
//        );
    }
}
