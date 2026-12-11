package dev.kostya.ticketplatform.common.dto.base;

import java.time.LocalTime;

/**
 * Concrete non-generic range wrapper for {@link LocalTime} query parameters so Spring MVC constructor
 * binding preserves the target time type instead of erasing {@code T} in {@link Range}.
 */
public record LocalTimeRange(
        LocalTime from,
        LocalTime to
) {
    public Range<LocalTime> toRange() {
        return new Range<>(from, to);
    }
}
