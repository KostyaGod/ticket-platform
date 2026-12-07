package dev.kostya.ticketplatform.order.integration.dto;

public record HallSeatDto(
        Long seatId,
        Integer rowNumber,
        Integer seatNumber,
        String seatType
) {
}
