package dev.kostya.ticketplatform.infrastructure.mapper;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.CityUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.CityDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.CityWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.City;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import org.mapstruct.*;

import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface CityMapper {
    City toEntity(CityCreateRequest request);

    @Mapping(target = "metadata", source = "entity")
    CityDetailsResponse toDetailsResponse(City entity);

    List<CityDetailsResponse> toDetailsResponseList(List<City> entityList);

    @Mapping(target = "children", source = "venues", qualifiedByName = "activeVenueReferences")
    @Mapping(target = "metadata", source = "entity")
    CityWithChildrenResponse toWithChildrenResponse(City entity);

    @Named("activeVenueReferences")
    default List<EntityReference<Venue>> mapActiveVenues(List<Venue> venues) {
        if (venues == null) {
            return List.of();
        }
        return venues.stream()
                .filter(v -> !v.isDeleted())
                .map(EntityReference::new)
                .toList();
    }

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(CityUpdateRequest request, @MappingTarget City entity);
}
