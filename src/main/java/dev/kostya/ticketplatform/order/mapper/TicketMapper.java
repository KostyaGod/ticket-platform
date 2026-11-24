package dev.kostya.ticketplatform.order.mapper;

import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.TicketResponse;
import dev.kostya.ticketplatform.order.entity.Ticket;
import org.mapstruct.*;

@Mapper(config = CentralMapperConfig.class)
public interface TicketMapper {
    @Mapping(target = "auditMetadata", source = "entity")
    TicketResponse toResponse(Ticket entity);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(TicketPriceUpdateRequest request, @MappingTarget Ticket entity);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(TicketStatusUpdateRequest request, @MappingTarget Ticket entity);
}
