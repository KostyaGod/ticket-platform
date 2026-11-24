package dev.kostya.ticketplatform.order.controllers;

import dev.kostya.ticketplatform.common.dto.response.ErrorResponse;
import dev.kostya.ticketplatform.order.dto.request.TicketGenerateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketPriceUpdateRequest;
import dev.kostya.ticketplatform.order.dto.request.TicketStatusUpdateRequest;
import dev.kostya.ticketplatform.order.dto.response.TicketGenerationResponse;
import dev.kostya.ticketplatform.order.dto.response.TicketResponse;
import dev.kostya.ticketplatform.order.services.TicketService;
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
import org.springframework.web.bind.annotation.*;

@Tag(name = "Билеты (Инвентарь сеансов)", description = "Генерация пула билетов, схема зала и управление доступностью мест")
@RestController
@RequestMapping("/tickets")
@RequiredArgsConstructor
public class TicketController {
    private final TicketService ticketService;

    @Operation(
            summary = "Генерация пула билетов для сеанса",
            description = "Создаёт билеты для всех активных мест зала с расчётом цены: basePrice + наценка по типу места"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Пул билетов успешно сгенерирован"),
            @ApiResponse(responseCode = "400", description = "Сеанс не SCHEDULED, пустой зал или ошибка валидации",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Сеанс не найден",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Билеты для этого сеанса уже были сгенерированы",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PostMapping("/sessions/{sessionId}/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketGenerationResponse generateTickets(
            @PathVariable Long sessionId,
            @Valid @RequestBody TicketGenerateRequest request
    ) {
        return ticketService.generateForSession(sessionId, request);
    }

    @Operation(
            summary = "Блокировка / разблокировка билета",
            description = "Переключает статус непроданного билета между AVAILABLE и BLOCKED"
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{ticketId}/status")
    @ResponseStatus(HttpStatus.OK)
    public TicketResponse updateTicketStatus(
            @PathVariable Long ticketId,
            @Valid @RequestBody TicketStatusUpdateRequest request
    ) {
        return ticketService.updateStatus(ticketId, request);
    }

    @Operation(
            summary = "Изменение цены непроданного билета",
            description = "Обновляет цену билета в статусе AVAILABLE или BLOCKED"
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{ticketId}/price")
    @ResponseStatus(HttpStatus.OK)
    public TicketResponse updateTicketPrice(
            @PathVariable Long ticketId,
            @Valid @RequestBody TicketPriceUpdateRequest request
    ) {
        return ticketService.updatePrice(ticketId, request);
    }
}
