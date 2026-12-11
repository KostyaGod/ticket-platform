package dev.kostya.ticketplatform.common.dto.base;

import java.time.Instant;

/**
 * Concrete non-generic range wrapper for {@link Instant} query parameters so Spring MVC constructor
 * binding preserves the target temporal type instead of erasing {@code T} in {@link Range}.
 */
public record InstantRange(
        Instant from,
        Instant to
) {
    public Range<Instant> toRange() {
        return new Range<>(from, to);
    }
}
