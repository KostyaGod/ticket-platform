package dev.kostya.ticketplatform.event.integration.controllers;


import dev.kostya.ticketplatform.event.integration.services.IntegrationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Внутренняя синхронизация (Sync API)", description = "Эндпоинты для выгрузки данных сессий и событий смежными микросервисами платформы")
@RestController
@RequestMapping("/internal/event/sync")
@RequiredArgsConstructor
public class IntegrationController {
    private final IntegrationService integrationService;
}
