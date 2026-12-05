package dev.kostya.ticketplatform.infrastructure.specifications;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallFilter;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import jakarta.persistence.criteria.Path;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;

import static dev.kostya.ticketplatform.common.specifications.SpecificationSupport.filterByMetadata;
import static dev.kostya.ticketplatform.common.specifications.SpecificationSupport.stringContains;
import static dev.kostya.ticketplatform.common.specifications.SpecificationSupport.equalTo;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HallSpecification {

    public static Specification<Hall> filterByHallFilter(HallFilter filter) {
        if (filter == null) return Specification.unrestricted();

        return Specification.allOf(
                stringContains( "name", filter.name() ),
                equalTo( "venue.id", filter.venueId() ),
                filterByMetadata( filter.metadataFilter() )
        );
    }

    public static Specification<Hall> accessibleBy(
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
            Path<Venue> venuePath = root.get("venue");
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
