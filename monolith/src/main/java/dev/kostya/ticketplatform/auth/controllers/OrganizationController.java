package dev.kostya.ticketplatform.auth.controllers;

import dev.kostya.ticketplatform.auth.dto.request.OrganizationCreateRequest;
import dev.kostya.ticketplatform.auth.dto.request.OrganizationUpdateRequest;
import dev.kostya.ticketplatform.auth.dto.response.OrganizationResponse;
import dev.kostya.ticketplatform.auth.services.OrganizationService;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Организации", description = "Управление организациями-владельцами площадок")
@RestController
@RequestMapping("/organizations")
@RequiredArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;

    // Список всех организаций (только для глобального админа)
    @PreAuthorize("hasAuthority('ORGANIZATION_WRITE')")
    @GetMapping
    public PageModel<OrganizationResponse> getAll(@PageableDefault(size = 20) Pageable pageable) {
        return organizationService.getAll(pageable);
    }

    // Карточка одной организации (доступ к конкретному id дополнительно проверяет AccessGuard внутри сервиса)
    @PreAuthorize("hasAuthority('ORGANIZATION_READ')")
    @GetMapping("/{id}")
    public OrganizationResponse getById(@PathVariable Long id) {
        return organizationService.getById(id);
    }

    // Создание новой организации (только глобальный админ)
    @PreAuthorize("hasAuthority('ORGANIZATION_WRITE')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrganizationResponse create(@Valid @RequestBody OrganizationCreateRequest request) {
        return organizationService.create(request);
    }

    // Обновление организации или её блокировка (только глобальный админ)
    @PreAuthorize("hasAuthority('ORGANIZATION_WRITE')")
    @PatchMapping("/{id}")
    public OrganizationResponse update(
            @PathVariable Long id,
            @Valid @RequestBody OrganizationUpdateRequest request
    ) {
        return organizationService.update(id, request);
    }

    // Мягкое удаление организации (опционально каскадно с пропусками)
    @PreAuthorize("hasAuthority('ORGANIZATION_WRITE')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean cascade
    ) {
        organizationService.delete(id, cascade);
    }

    // Восстановление мягко удалённой организации
    @PreAuthorize("hasAuthority('ORGANIZATION_WRITE')")
    @PostMapping("/{id}/restore")
    public OrganizationResponse restore(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean cascade
    ) {
        return organizationService.restore(id, cascade);
    }
}
