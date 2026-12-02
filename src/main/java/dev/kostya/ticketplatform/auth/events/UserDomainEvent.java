package dev.kostya.ticketplatform.auth.events;

import dev.kostya.ticketplatform.auth.enums.UserStatus;

public sealed interface UserDomainEvent extends AuthAccessEvent {
    record AccessAttributesChanged(Long userId, UserStatus newStatus) implements UserDomainEvent {}
    record Deleted(Long userId) implements UserDomainEvent {}
    record Restored(Long userId) implements UserDomainEvent {}
}
