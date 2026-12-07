package dev.kostya.ticketplatform.auth.events;

public sealed interface ScopeDomainEvent extends AuthAccessEvent {
    record Assigned(Long userId) implements ScopeDomainEvent {}
    record Revoked(Long userId) implements ScopeDomainEvent {}
}
