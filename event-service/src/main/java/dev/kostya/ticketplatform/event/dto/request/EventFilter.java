package dev.kostya.ticketplatform.event.dto.request;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadataFilter;
import dev.kostya.ticketplatform.common.dto.base.LocalDateRange;

import java.time.LocalDate;

public record EventFilter(
        String name,
        String description,
        String category,
        Integer ageLimit,
        LocalDateRange releaseDateRange,
        EntityMetadataFilter metadataFilter
) { }
