package dev.kostya.ticketplatform.common.enums;


public enum Role {
    ROLE_CLIENT,
    ROLE_STAFF,
    ROLE_ADMIN,
    ROLE_SERVER,

    @Deprecated ROLE_MANAGER,
    @Deprecated ROLE_CASHIER
}
