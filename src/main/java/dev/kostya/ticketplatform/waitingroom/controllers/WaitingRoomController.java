package dev.kostya.ticketplatform.waitingroom.controllers;

import dev.kostya.ticketplatform.common.dto.response.ErrorResponse;
import dev.kostya.ticketplatform.common.security.UserPrincipal;
import dev.kostya.ticketplatform.waitingroom.dto.response.WaitingRoomStatusResponse;
import dev.kostya.ticketplatform.waitingroom.services.WaitingRoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Комната ожидания (Waiting Room)", description = "Очередь допуска на схему зала и выдача X-Queue-Token")
@RestController
@RequestMapping("/waiting-room/sessions/{sessionId}")
@RequiredArgsConstructor
public class WaitingRoomController {
    private final WaitingRoomService waitingRoomService;

    @Operation(
            summary = "Войти в комнату ожидания сеанса",
            description = "Если есть свободные слоты и очередь пуста — сразу возвращает ADMITTED и queueToken. Иначе ставит в очередь CLIENT или CASHIER"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Статус допуска или позиция в очереди"),
            @ApiResponse(responseCode = "400", description = "Продажи на сеанс не открыты",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Нет прав на покупку или продажу на данной площадке",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Сеанс не найден",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('CLIENT') or hasAuthority('ORDER_SELL')")
    @PostMapping("/join")
    @ResponseStatus(HttpStatus.OK)
    public WaitingRoomStatusResponse join(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return waitingRoomService.join(sessionId, principal);
    }

    @Operation(
            summary = "Проверить статус в комнате ожидания",
            description = "Используется для поллинга позиции в очереди и получения queueToken после продвижения в активную комнату"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Актуальный статус: ADMITTED, QUEUED или NOT_IN_ROOM"),
            @ApiResponse(responseCode = "403", description = "Недостаточно прав",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('CLIENT') or hasAuthority('ORDER_SELL')")
    @GetMapping("/status")
    @ResponseStatus(HttpStatus.OK)
    public WaitingRoomStatusResponse getStatus(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return waitingRoomService.getStatus(sessionId, principal);
    }

    @Operation(
            summary = "Покинуть комнату ожидания",
            description = "Идемпотентно удаляет пользователя из активной комнаты и очередей ожидания, освобождая слот для следующих пользователей"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Пользователь удалён из комнаты ожидания"),
            @ApiResponse(responseCode = "403", description = "Недостаточно прав",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('CLIENT') or hasAuthority('ORDER_SELL')")
    @DeleteMapping("/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        waitingRoomService.leave(sessionId, principal);
    }
}
