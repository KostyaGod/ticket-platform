package dev.kostya.ticketplatform.auth.events;

import java.util.List;

public record OrganizationUsersAccessChangedEvent(
        List<Long> userIds
) {
    public OrganizationUsersAccessChangedEvent {
        userIds = List.copyOf(userIds);
    }
}
