package dev.kostya.ticketplatform.event.dto.request;

import dev.kostya.ticketplatform.common.dto.base.EntityMetadataFilter;
import dev.kostya.ticketplatform.common.dto.base.InstantRange;
import java.time.Instant;

import dev.kostya.ticketplatform.common.enums.EventSessionStatus;

public record SessionFilter(
        Long eventId,
        Long cityId,
        Long hallId,
        Long venueId,
        Long organizationId,
        EventSessionStatus eventStatus,
        InstantRange salesTimeFilter, // ??
        InstantRange sessionTimeFilter, // ??
        EntityMetadataFilter metadataFilter
) { }
