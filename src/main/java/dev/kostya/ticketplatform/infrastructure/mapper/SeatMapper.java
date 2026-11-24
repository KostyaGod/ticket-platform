package dev.kostya.ticketplatform.infrastructure.mapper;

import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.SeatUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.SeatDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;
import org.mapstruct.*;

@Mapper(config = CentralMapperConfig.class)
public interface SeatMapper extends CentralMapperConfig {
    @Mapping(target = "hall.id", source = "hallId")
    @Mapping(target = "seatType", source = "seatType", defaultValue = "STANDARD")
    Seat toEntity(SeatCreateRequest seat);

    @Mapping(target = "metadata", source = "entity")
    SeatDetailsResponse toDetailsResponse(Seat entity);

    EntityReference<Seat> toReference(Seat entity);

    @Mapping(target = "hall.id", source = "hallId")
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(SeatUpdateRequest request, @MappingTarget Seat entity);
}
