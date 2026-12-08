package dev.kostya.ticketplatform.event.integration.controllers;


import dev.kostya.ticketplatform.event.integration.dto.EventSessionSyncDto;
import dev.kostya.ticketplatform.event.integration.services.IntegrationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Внутренняя синхронизация (Sync API)", description = "Эндпоинты для выгрузки данных сессий и синхронизации снапшотов")
@RestController
@RequestMapping("/internal/event")
@RequiredArgsConstructor
public class IntegrationController {
    private final IntegrationService integrationService;

    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<EventSessionSyncDto> getSession(@PathVariable Long sessionId) {
        return integrationService.getActiveSession(sessionId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/sessions")
    public List<EventSessionSyncDto> getSessions(@RequestParam List<Long> ids) {
        return integrationService.getActiveSessionsByIds(ids);
    }

    @PostMapping("/sync")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void synchronizeInfrastructure() {
        integrationService.synchronize();
    }
}
