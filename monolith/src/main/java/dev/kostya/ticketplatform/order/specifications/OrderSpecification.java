package dev.kostya.ticketplatform.order.specifications;

import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.dto.request.OrderFilter;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderItem;
import dev.kostya.ticketplatform.order.entity.OrderSessionSnapshot;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;

import static dev.kostya.ticketplatform.common.specifications.SpecificationSupport.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OrderSpecification {

    public static Specification<Order> build(OrderFilter filter) {
        if (filter == null) {
            return Specification.unrestricted();
        }

        return Specification.allOf(
                stringContains( "orderNumber", filter.orderNumber() ),
                equalTo( "userId", filter.userId() ),
                equalTo( "cashierId", filter.cashierId() ),
                equalTo( "orderStatus", filter.orderStatus() ),
                between( "createdAt", filter.createdAtRange() )
        );
    }

    public static Specification<Order> accessibleBy(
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
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<OrderItem> item = subquery.from(OrderItem.class);
            Root<OrderSessionSnapshot> snapshot = subquery.from(OrderSessionSnapshot.class);

            Predicate orderMatch = cb.equal(item.get("order"), root);
            Predicate sessionMatch = cb.equal(item.get("eventSessionId"), snapshot.get("id"));
            Predicate scopeMatch;

            if (!orgIds.isEmpty() && !venueIds.isEmpty()) {
                scopeMatch = cb.or(
                        snapshot.get("organizationId").in(orgIds),
                        snapshot.get("venueId").in(venueIds)
                );
            } else if (!orgIds.isEmpty()) {
                scopeMatch = snapshot.get("organizationId").in(orgIds);
            } else {
                scopeMatch = snapshot.get("venueId").in(venueIds);
            }

            subquery.select(item.get("id"))
                    .where(cb.and(orderMatch, sessionMatch, scopeMatch));
            return cb.exists(subquery);
        };
    }
}
