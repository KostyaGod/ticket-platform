package dev.kostya.ticketplatform.order.mapper;

import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.SeatMapItemResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketDetailsResponse;
import dev.kostya.ticketplatform.order.entity.Ticket;
import dev.kostya.ticketplatform.order.enums.SeatMapItemStatus;
import org.mapstruct.*;

@Mapper(config = CentralMapperConfig.class)
public interface TicketMapper {
    @Mapping(target = "auditMetadata", source = "entity")
    TicketDetailsResponse toResponse(Ticket entity);

    @Mapping(target = "ticketId", source = "entity.id")
    @Mapping(target = "status", source = "status")
    SeatMapItemResponse toResponse(Ticket entity, SeatMapItemStatus status);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(TicketPriceUpdateRequest request, @MappingTarget Ticket entity);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(TicketStatusUpdateRequest request, @MappingTarget Ticket entity);
}
