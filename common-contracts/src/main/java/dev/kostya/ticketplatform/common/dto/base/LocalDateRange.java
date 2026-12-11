package dev.kostya.ticketplatform.common.dto.base;

import java.time.LocalDate;

/**
 * Concrete non-generic range wrapper for {@link LocalDate} query parameters so Spring MVC constructor
 * binding preserves the target date type instead of erasing {@code T} in {@link Range}.
 */
public record LocalDateRange(
        LocalDate from,
        LocalDate to
) {
    public Range<LocalDate> toRange() {
        return new Range<>(from, to);
    }
}
