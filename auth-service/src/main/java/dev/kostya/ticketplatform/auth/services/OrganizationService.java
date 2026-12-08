package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.OrganizationCreateRequest;
import dev.kostya.ticketplatform.auth.dto.request.OrganizationUpdateRequest;
import dev.kostya.ticketplatform.auth.dto.response.OrganizationResponse;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import org.springframework.data.domain.Pageable;

public interface OrganizationService {
    PageModel<OrganizationResponse> getAll(Pageable pageable);

    OrganizationResponse getById(Long id);

    OrganizationResponse create(OrganizationCreateRequest request);

    OrganizationResponse update(Long id, OrganizationUpdateRequest request);

    void delete(Long id, boolean cascade);

    OrganizationResponse restore(Long id, boolean cascade);
}
