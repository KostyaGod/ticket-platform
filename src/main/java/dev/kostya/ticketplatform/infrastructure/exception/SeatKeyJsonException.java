package dev.kostya.ticketplatform.infrastructure.exception;

import dev.kostya.ticketplatform.common.exception.BadRequestException;

public class SeatKeyJsonException extends BadRequestException {
    public SeatKeyJsonException(String message) {
        super(message);
    }
}
