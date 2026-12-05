package dev.kostya.ticketplatform.infrastructure.specifications;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueFilter;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;

import static dev.kostya.ticketplatform.common.specifications.SpecificationSupport.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VenueSpecification {

    public static Specification<Venue> filterByVenueFilter(VenueFilter filter) {
        if (filter == null) return Specification.unrestricted();

        return Specification.allOf(
                stringContains( "name", filter.name() ),
                equalTo( "city.id", filter.cityId() ),
                filterByMetadata( filter.metadataFilter() )
        );
    }

    public static Specification<Venue> accessibleBy(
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
            if (!orgIds.isEmpty() && !venueIds.isEmpty()) {
                return cb.or(
                        root.get("organizationId").in(orgIds),
                        root.get("id").in(venueIds)
                );
            }
            if (!orgIds.isEmpty()) {
                return root.get("organizationId").in(orgIds);
            }
            return root.get("id").in(venueIds);
        };
    }
}
