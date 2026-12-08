package dev.kostya.ticketplatform.order.controllers;

import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.common.dto.response.ErrorResponse;
import dev.kostya.ticketplatform.order.dto.request.SeatHoldRequest;
import dev.kostya.ticketplatform.order.dto.response.HoldStateResponse;
import dev.kostya.ticketplatform.order.services.SeatHoldService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Удержание мест (Seat Holds)", description = "Атомарная временная бронь мест в Redis с TTL")
@RestController
@RequestMapping("/holds")
@RequiredArgsConstructor
public class SeatHoldController {

    private final SeatHoldService seatHoldService;

    @Operation(
            summary = "Удержать выбранные места",
            description = "Атомарно удерживает дельту мест в Redis и возвращает актуальный снимок корзины пользователя на сеансе"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Места удержаны, возвращено актуальное состояние корзины"),
            @ApiResponse(responseCode = "400", description = "Превышен лимит мест, продажи закрыты или ошибка валидации",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Нет доступа в комнату выбора мест",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Одно или несколько мест уже заняты другим пользователем",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('CLIENT') or hasAuthority('ORDER_SELL')")
    @PostMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.OK)
    public HoldStateResponse holdSeats(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SeatHoldRequest request
    ) {
        return seatHoldService.holdSeats(sessionId, principal, request);
    }

    @Operation(
            summary = "Снять удержание с выбранных мест",
            description = "Освобождает переданную дельту мест (только если они принадлежат текущему пользователю) и возвращает обновлённый снимок корзины"
    )
    @PreAuthorize("hasRole('CLIENT') or hasAuthority('ORDER_SELL')")
    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.OK)
    public HoldStateResponse releaseSeats(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SeatHoldRequest request
    ) {
        return seatHoldService.releaseSeats(sessionId, principal.getId(), request);
    }

    @Operation(
            summary = "Получить текущие удержанные места пользователя на сеансе",
            description = "Используется клиентом JavaFX для восстановления корзины и таймера после перезагрузки экрана"
    )
    @PreAuthorize("hasRole('CLIENT') or hasAuthority('ORDER_SELL')")
    @GetMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.OK)
    public HoldStateResponse getMyHolds(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long sessionId
    ) {
        return seatHoldService.getUserHolds(sessionId, principal.getId());
    }
}
