package dev.kostya.ticketplatform.infrastructure.specifications;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatFilter;
import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import jakarta.persistence.criteria.Path;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;

import static dev.kostya.ticketplatform.common.specifications.SpecificationSupport.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SeatSpecification {

    public static Specification<Seat> filterByRowNumberAndSeatNumber(
            Integer rowNumber,
            Integer seatNumber
    ) {
        return Specification.allOf(
                equalTo( "rowNumber", rowNumber ),
                equalTo( "seatNumber", seatNumber ),
                filterByDeleted( null )
        );
    }

    public static Specification<Seat> filterBySeatFilter(SeatFilter filter) {
        if (filter == null) return Specification.unrestricted();

        return Specification.allOf(
                equalTo( "hall.id", filter.hallId() ),
                equalTo( "rowNumber", filter.rowNumber() ),
                equalTo( "seatNumber", filter.seatNumber() ),
                equalTo( "seatType", filter.seatType() ),
                filterByMetadata( filter.metadataFilter() )
        );
    }

    public static Specification<Seat> accessibleBy(
            UserPrincipal principal,
            Permission permission
    ) {
        if (principal.hasGlobalAccess()) {
            return Specification.unrestricted();
        }
        Set<Long> orgIds = principal.organizationIdsWithPermission(permission);
        Set<Long> venueIds = principal.explicitVenueIdsWithPermission(permission);
        if (orgIds.isEmpty() && venueIds.isEmpty()) {
            return (root, query, cb) -> cb.disjunction();
        }
        return (root, query, cb) -> {
            Path<Venue> venuePath = root.get("hall").get("venue");
            if (!orgIds.isEmpty() && !venueIds.isEmpty()) {
                return cb.or(
                        venuePath.get("organizationId").in(orgIds),
                        venuePath.get("id").in(venueIds)
                );
            }
            if (!orgIds.isEmpty()) {
                return venuePath.get("organizationId").in(orgIds);
            }
            return venuePath.get("id").in(venueIds);
        };
    }
}
