package dev.kostya.ticketplatform.infrastructure.mapper;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.mapper.CentralMapperConfig;
import dev.kostya.ticketplatform.infrastructure.dto.base.SeatKey;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallCreateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.request.HallUpdateRequest;
import dev.kostya.ticketplatform.infrastructure.dto.response.HallDetailsResponse;
import dev.kostya.ticketplatform.infrastructure.dto.response.HallWithChildrenResponse;
import dev.kostya.ticketplatform.infrastructure.entity.Hall;
import dev.kostya.ticketplatform.infrastructure.entity.Seat;
import dev.kostya.ticketplatform.infrastructure.enums.SeatType;
import org.mapstruct.*;

import java.util.List;
import java.util.Map;

@Mapper(config = CentralMapperConfig.class)
public interface HallMapper {
    @Mapping(target = "venue", ignore = true)
    Hall toEntity(HallCreateRequest request);

    @AfterMapping
    default void generateSeats(HallCreateRequest request, @MappingTarget Hall hall) {
        if (request.seatMap() == null) return;

        int rows = request.seatMap().rowCount();
        int seatInRow = request.seatMap().seatCount();
        Map<SeatKey, SeatType> seatTypes = request.seatMap().rowTypes() != null
                ? request.seatMap().rowTypes()
                : Map.of();

        for (int r = 1; r <= rows; r++) {
            for (int s = 1; s <= seatInRow; s++) {
                Seat seat = new Seat();
                seat.setRowNumber( r );
                seat.setSeatNumber( s );

                SeatType seatType = seatTypes.getOrDefault(
                        new SeatKey( r, s ),
                        SeatType.STANDARD
                );
                seat.setSeatType( seatType );

                hall.addSeat( seat );
            }
        }
    }

    @Mapping(target = "metadata", source = "entity")
    HallDetailsResponse toDetailsResponse(Hall entity);

    List<HallDetailsResponse> toDetailsResponseList(List<Hall> entityList);

    @Mapping(target = "children", source = "seats", qualifiedByName = "activeSeatReferences")
    @Mapping(target = "metadata", source = "entity")
    HallWithChildrenResponse toWithChildrenResponse(Hall entity);

    @Named("activeSeatReferences")
    default List<EntityReference<Seat>> mapActiveSeats(List<Seat> seats) {
        if (seats == null) {
            return List.of();
        }
        return seats.stream()
                .filter(s -> !s.isDeleted())
                .map(EntityReference::new)
                .toList();
    }

    @Mapping(target = "venue", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateEntityFromDto(HallUpdateRequest request, @MappingTarget Hall entity);

    @AfterMapping
    default void updateSeatTypes(HallUpdateRequest request, @MappingTarget Hall hall) {
        if (request.rowTypes() == null || request.rowTypes().isEmpty()) return;

        for (Seat seat : hall.getSeats()) {
            if (!seat.isDeleted() && request.rowTypes().containsKey(
                    new SeatKey( seat.getRowNumber(), seat.getSeatNumber())
            )) {
                SeatType seatType = request.rowTypes().getOrDefault(
                        new SeatKey( seat.getRowNumber(), seat.getSeatNumber() ),
                        SeatType.STANDARD
                );
                seat.setSeatType( seatType );
            }
        }
    }
}
