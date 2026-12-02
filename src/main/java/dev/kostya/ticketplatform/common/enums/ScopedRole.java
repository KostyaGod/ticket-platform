package dev.kostya.ticketplatform.common.enums;

import lombok.Getter;

import java.util.EnumSet;
import java.util.Set;

public enum ScopedRole {
    MANAGER(EnumSet.of(
            Permission.INFRASTRUCTURE_READ,
            Permission.INFRASTRUCTURE_WRITE,
            Permission.EVENT_READ,
            Permission.EVENT_WRITE,
            Permission.TICKET_READ,
            Permission.TICKET_WRITE,
            Permission.ORDER_READ,
            Permission.ORDER_REFUND,
            Permission.ANALYTICS_READ,
            Permission.ORGANIZATION_READ
    ), false),

    CASHIER(EnumSet.of(
            Permission.EVENT_READ,
            Permission.TICKET_READ,
            Permission.ORDER_READ,
            Permission.ORDER_SELL,
            Permission.ORDER_REFUND
    ), true),

    ANALYST(EnumSet.of(
            Permission.INFRASTRUCTURE_READ,
            Permission.EVENT_READ,
            Permission.TICKET_READ,
            Permission.ORDER_READ,
            Permission.ANALYTICS_READ,
            Permission.ORGANIZATION_READ
    ), false);

    private final Set<Permission> permissions;
    @Getter
    private final boolean venueRequired;

    ScopedRole(Set<Permission> permissions, boolean venueRequired) {
        this.permissions = Set.copyOf(permissions);
        this.venueRequired = venueRequired;
    }

    public Set<Permission> permissions() {
        return permissions;
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }
}
