package dev.kostya.ticketplatform.infrastructure.dto.base;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import dev.kostya.ticketplatform.infrastructure.exception.SeatKeyJsonException;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record SeatKey(
        @PositiveOrZero(message = "Row number must be positive or zero")
        Integer row,

        @Positive(message = "Seat number must be positive")
        Integer seat
) {
    @JsonCreator
    public static SeatKey fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new SeatKeyJsonException("SeatKey must not be blank");
        }

        String[] parts = value.trim().split("-");

        if (parts.length != 2) {
            throw new SeatKeyJsonException(
                    "Invalid SeatKey format: '" + value
                            + "'. Expected 'row-seat' (e.g. '1-5')"
            );
        }

        try {
            int row = Integer.parseInt(parts[0].trim());
            int seat = Integer.parseInt(parts[1].trim());
            return new SeatKey(row, seat);
        } catch (NumberFormatException e) {
            throw new SeatKeyJsonException(
                    "Row and seat in SeatKey must be valid integers: '"
                            + value + "'"
            );
        }
    }

    @JsonValue
    public String toKeyString() {
        return row + "-" + seat;
    }
}
