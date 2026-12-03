package dev.kostya.ticketplatform.waitingroom.services;

import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.waitingroom.dto.response.WaitingRoomStatusResponse;

public interface WaitingRoomService {
    WaitingRoomStatusResponse join(Long sessionId, UserPrincipal principal);
    WaitingRoomStatusResponse getStatus(Long sessionId, UserPrincipal principal);
    void leave(Long sessionId, UserPrincipal principal);

}
