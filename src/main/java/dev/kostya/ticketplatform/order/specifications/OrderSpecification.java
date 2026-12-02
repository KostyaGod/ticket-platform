package dev.kostya.ticketplatform.order.specifications;

import dev.kostya.ticketplatform.order.dto.request.OrderFilter;
import dev.kostya.ticketplatform.order.entity.Order;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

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
}
