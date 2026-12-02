package dev.kostya.ticketplatform.event.mapper;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.event.dto.request.EventCreateRequest;
import dev.kostya.ticketplatform.event.dto.request.EventUpdateRequest;
import dev.kostya.ticketplatform.event.dto.response.EventDetailsResponse;
import dev.kostya.ticketplatform.event.entity.Event;
import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;
import org.mapstruct.*;

import java.util.List;

@Mapper(config = CentralMapperConfig.class)
public interface EventMapper extends CentralMapperConfig {
    @Mapping(source = "title", target = "name")
    Event toEntity(EventCreateRequest request);

    @Mapping(source = "name", target = "title")
    @Mapping(target = "metadata", source = "event")
    EventDetailsResponse toDetailsResponse(Event event);

    EntityReference<Event> toReference(IdentifiableAndNamed dto);

    List<EntityReference<Event>> toReferenceList(List<IdentifiableAndNamed> dtoList);

    List<EventDetailsResponse> toDetailsResponseList(List<Event> events);

    Event toEntity(IdentifiableAndNamed dto);

    @Mapping(source = "title", target = "name")
    @Mapping(source = "catalog", target = "category")
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(EventUpdateRequest request, @MappingTarget Event entity);
}
