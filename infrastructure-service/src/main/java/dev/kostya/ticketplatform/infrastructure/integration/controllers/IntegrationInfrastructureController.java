package dev.kostya.ticketplatform.infrastructure.integration.controllers;

import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.infrastructure.integration.dto.SeatSyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.services.SyncService;
import dev.kostya.ticketplatform.infrastructure.integration.dto.CitySyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.HallSyncDto;
import dev.kostya.ticketplatform.infrastructure.integration.dto.VenueSyncDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Внутренняя синхронизация (Sync API)", description = "Эндпоинты для выгрузки данных инфраструктуры смежными микросервисами платформы")
@RestController
@RequestMapping("/internal/infrastructure/sync")
@RequiredArgsConstructor
public class IntegrationInfrastructureController {
    private final SyncService syncService;

    @Operation(
            summary = "Синхронизация городов",
            description = "Выгружает пагинированный список городов в формате интеграционного DTO для внешних сервисов"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Данные синхронизации городов получены")
    })
    @GetMapping("/cities")
    public PageModel<CitySyncDto> getCities(Pageable pageable) {
        return syncService.getCities(pageable);
    }

    @Operation(
            summary = "Синхронизация площадок",
            description = "Выгружает пагинированный список площадок/кинотеатров для внешних сервисов"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Данные синхронизации площадок получены")
    })
    @GetMapping("/venues")
    public PageModel<VenueSyncDto> getVenues(Pageable pageable) {
        return syncService.getVenues(pageable);
    }

    @Operation(
            summary = "Синхронизация залов",
            description = "Выгружает пагинированный список зрительных залов для внешних сервисов"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Данные синхронизации залов получены")
    })
    @GetMapping("/halls")
    public PageModel<HallSyncDto> getHalls(Pageable pageable) {
        return syncService.getHalls(pageable);
    }

    @Operation(
            summary = "Синхронизация посадочных мест",
            description = "Выгружает пагинированный список посадочных мест для внешних сервисов"
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Данные синхронизации мест получены")
    })
    @GetMapping("/seats/{hallId}")
    public List<SeatSyncDto> getSeats(
            @PathVariable Long hallId
    ) {
        return syncService.getSeats( hallId );
    }

    // Возвращает organizationId активной площадки или 404, если площадка не найдена/удалена
    @GetMapping("/venues/{venueId}/organization-id")
    public ResponseEntity<Long> getVenueOrganizationId(@PathVariable Long venueId) {
        return syncService.findActiveVenueOrganizationId(venueId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // Проверяет наличие активных площадок у организации перед её удалением
    @GetMapping("/organizations/{organizationId}/venues/exists")
    public boolean hasActiveVenues(@PathVariable Long organizationId) {
        return syncService.hasActiveVenues(organizationId);
    }
}
