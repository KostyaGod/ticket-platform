package dev.kostya.ticketplatform.infrastructure.mapper;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.VenueUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.VenueDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.VenueWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.entity.Venue;
import org.mapstruct.*;

import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface VenueMapper {
    @Mapping(target = "city", ignore = true)
    Venue toEntity(VenueCreateRequest request);

    @Mapping(target = "metadata", source = "entity")
    VenueDetailsResponse toDetailsResponse(Venue entity);

    List<VenueDetailsResponse> toDetailsResponseList(List<Venue> entityList);

    @Mapping(target = "children", source = "halls", qualifiedByName = "activeHallReferences")
    @Mapping(target = "metadata", source = "entity")
    VenueWithChildrenResponse toWithChildrenResponse(Venue entity);

    @Named("activeHallReferences")
    default List<EntityReference<Hall>> mapActiveHalls(List<Hall> halls) {
        if (halls == null) {
            return List.of();
        }
        return halls.stream()
                .filter(h -> !h.isDeleted())
                .map(EntityReference::new)
                .toList();
    }

    @Mapping(target = "city", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(VenueUpdateRequest request, @MappingTarget Venue entity);
}
