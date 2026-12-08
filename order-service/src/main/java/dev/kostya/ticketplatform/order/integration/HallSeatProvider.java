package dev.kostya.ticketplatform.order.integration;

import dev.kostya.ticketplatform.order.integration.dto.HallSeatDto;

import java.util.List;

public interface HallSeatProvider {
    List<HallSeatDto> getActiveSeatsByHallId(Long hallId);
}
