package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.ScopeAssignRequest;
import dev.kostya.ticketplatform.auth.dto.response.ScopeResponse;

import java.util.List;

public interface ScopeService {
    List<ScopeResponse> getUserScopes(Long userId);

    ScopeResponse assignScope(Long userId, ScopeAssignRequest request);

    void revokeScope(Long userId, Long scopeId);
}
