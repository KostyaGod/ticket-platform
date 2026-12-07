package dev.kostya.ticketplatform.order.mapper;

import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.order.dto.response.*;
import dev.kostya.ticketplatform.order.entity.Order;
import dev.kostya.ticketplatform.order.entity.OrderItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface OrderMapper {
    // --- Для админа и кассира ---
    @Mapping(target = "auditMetadata", source = "entity")
    OrderSummaryResponse toSummary(Order entity);

    List<OrderSummaryResponse> toSummaryList(List<Order> entities);

    @Mapping(target = "auditMetadata", source = "entity")
    OrderDetailsResponse toDetails(Order entity);

    @Mapping(target = "ticketId", source = "ticket.id")
    OrderItemResponse toItemResponse(OrderItem entity);

    // --- Для клиента (без audit-метадаты и внутренних ID) ---
    TicketResponse toClientTicket(OrderItem entity);

    TicketResponse toClientTicket(OrderItemResponse entity);

    CheckoutAcceptedResponse toCheckoutAccepted(OrderDetailsResponse entity);
}
