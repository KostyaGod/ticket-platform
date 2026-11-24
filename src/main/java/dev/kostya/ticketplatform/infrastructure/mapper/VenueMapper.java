package dev.kostya.ticketplatform.infrastructure.mapper;

import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.VenueDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.VenueWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import org.mapstruct.*;

import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface VenueMapper extends CentralMapperConfig {
    @Mapping(target = "city.id", source = "cityId")
    Venue toEntity(VenueCreateRequest request);

    @Mapping(target = "metadata", source = "entity")
    VenueDetailsResponse toDetailsResponse(Venue entity);

    List<VenueDetailsResponse> toDetailsResponseList(List<Venue> entityList);

    @Mapping(target = "children", source = "halls")
    @Mapping(target = "metadata", source = "entity")
    VenueWithChildrenResponse toWithChildrenResponse(Venue entity);

    @Mapping(target = "city.id", source = "cityId")
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(VenueUpdateRequest request, @MappingTarget Venue entity);
}
