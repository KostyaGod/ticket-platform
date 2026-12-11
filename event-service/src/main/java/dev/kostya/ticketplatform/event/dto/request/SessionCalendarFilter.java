package dev.kostya.ticketplatform.event.dto.request;

import dev.kostya.ticketplatform.common.dto.base.InstantRange;
import dev.kostya.ticketplatform.common.dto.base.LocalTimeRange;

public record SessionCalendarFilter(
        InstantRange date,
        LocalTimeRange time
) { }
