package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.infrastructure.repositories.SeatRepository;
import dev.kostya.ticketplatform.order.integration.dto.HallSeatDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class LocalHallSeatProvider implements HallSeatProvider {
    private final SeatRepository seatRepository;

    @Override
    public List<HallSeatDto> getActiveSeatsByHallId(Long hallId) {
        return seatRepository.findAllActiveByHallIdForIntegration(hallId)
                .stream()
                .map( s -> new HallSeatDto(
                        s.id(),
                        s.rowNumber(),
                        s.seatNumber(),
                        s.seatType().toString()
                ))
                .toList();
    }
}
