package dev.kostya.ticketplatform.auth.controllers;

import dev.kostya.ticketplatform.auth.dto.request.ScopeAssignRequest;
import dev.kostya.ticketplatform.auth.dto.response.ScopeResponse;
import dev.kostya.ticketplatform.auth.services.ScopeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Области доступа (Scopes)", description = "Выдача и отзыв ролей сотрудников по организациям и площадкам")
@RestController
@RequestMapping("/users/{userId}/scopes")
@RequiredArgsConstructor
public class ScopeController {

    private final ScopeService scopeService;

    // Просмотр всех выданных пропусков сотрудника
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    @GetMapping
    public List<ScopeResponse> getUserScopes(@PathVariable Long userId) {
        return scopeService.getUserScopes(userId);
    }

    // Выдача сотруднику нового пропуска (организация + опционально площадка + роль)
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ScopeResponse assignScope(
            @PathVariable Long userId,
            @Valid @RequestBody ScopeAssignRequest request
    ) {
        return scopeService.assignScope(userId, request);
    }

    // Отзыв пропуска сотрудника (с мгновенным сбросом прав в Redis)
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    @DeleteMapping("/{scopeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeScope(
            @PathVariable Long userId,
            @PathVariable Long scopeId
    ) {
        scopeService.revokeScope(userId, scopeId);
    }
}
