package dev.kostya.ticketplatform.infrastructure.mapper;

import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.CityDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.CityWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.City;
import org.mapstruct.*;

import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface CityMapper extends CentralMapperConfig {
    City toEntity(CityCreateRequest request);

    @Mapping(target = "metadata", source = "entity")
    CityDetailsResponse toDetailsResponse(City entity);

    List<CityDetailsResponse> toDetailsResponseList(List<City> entityList);

    @Mapping(target = "children", source = "venues")
    @Mapping(target = "metadata", source = "entity")
    CityWithChildrenResponse toWithChildrenResponse(City entity);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(CityUpdateRequest request, @MappingTarget City entity);
}
