package dev.kostya.ticketplatform.auth.events;

public sealed interface AuthAccessEvent permits UserDomainEvent, ScopeDomainEvent {
    Long userId();
}
