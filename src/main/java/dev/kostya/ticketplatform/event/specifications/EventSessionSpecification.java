package dev.kostya.ticketplatform.event.specifications;

import dev.kostya.ticketplatform.common.dto.base.Range;
import dev.kostya.ticketplatform.common.enums.DeletedViewFilter;
import dev.kostya.ticketplatform.common.enums.EntityStatus;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.event.dto.request.SessionFilter;
import dev.kostya.ticketplatform.event.entity.EventSession;
import dev.kostya.ticketplatform.common.enums.EventSessionStatus;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Set;

import static dev.kostya.ticketplatform.common.specifications.SpecificationSupport.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EventSessionSpecification {

    public static Specification<EventSession> filterByEventAndDeleted(
            Long eventId,
            DeletedViewFilter deletedFilter
    ) {
        return Specification.allOf(
                equalTo( "event.id", eventId ),
                filterByDeleted( deletedFilter )
        );
    }

    public static Specification<EventSession> filterByEventAndDateRange(
            Long eventId,
            Range<Instant> dateFilter
    ) {
        return Specification.allOf(
                equalTo( "event.id", eventId ),
                equalTo( "eventStatus", EventSessionStatus.SCHEDULED ),
                equalTo( "status", EntityStatus.ACTIVE ),
                between( "startAt", dateFilter ),
                filterByDeleted( null )
        );
    }

    public static Specification<EventSession> filterBySessionFilter(SessionFilter filter) {
        if (filter == null) {
            return filterByMetadata( null );
        }

        return Specification.allOf(
                equalTo( "event.id", filter.eventId() ),
                equalTo( "city.id", filter.cityId() ),
                equalTo( "hall.id", filter.hallId() ),
                equalTo( "venue.id", filter.venueId() ),
                equalTo( "organizationId", filter.organizationId() ),
                equalTo( "eventStatus", filter.eventStatus() ),
                between( "salesStartAt", filter.salesTimeFilter() ),
                between( "startAt", filter.sessionTimeFilter() ),
                filterByMetadata( filter.metadataFilter() )
        );
    }

    public static Specification<EventSession> accessibleBy(
            UserPrincipal principal,
            Permission permission
    ) {
        if (principal.hasGlobalAccess()) {
            return Specification.unrestricted();
        }

        Set<Long> orgIds = principal.organizationIdsWithPermission( permission );
        Set<Long> venueIds = principal.explicitVenueIdsWithPermission( permission );

        if (orgIds.isEmpty() && venueIds.isEmpty()) {
            return (root, query, cb) -> cb.disjunction();
        }

        return (root, query, cb) -> {
            if (!orgIds.isEmpty() && !venueIds.isEmpty()) {
                return cb.or(
                        root.get( "organizationId" ).in( orgIds ),
                        root.get( "venue" ).get( "id" ).in( venueIds )
                );
            }
            if (!orgIds.isEmpty()) {
                return root.get( "organizationId" ).in( orgIds );
            }
            return root.get( "venue" ).get( "id" ).in( venueIds );
        };
    }
}
