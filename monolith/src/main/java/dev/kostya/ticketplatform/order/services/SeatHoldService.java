package dev.kostya.ticketplatform.order.services;

import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.order.dto.request.SeatHoldRequest;
import dev.kostya.ticketplatform.order.dto.response.HoldStateResponse;

public interface SeatHoldService {
    HoldStateResponse holdSeats(
            Long sessionId,
            UserPrincipal principal,
            SeatHoldRequest request
    );

    HoldStateResponse releaseSeats(Long sessionId, Long userId, SeatHoldRequest request);

    HoldStateResponse getUserHolds(Long sessionId, Long userId);
}
