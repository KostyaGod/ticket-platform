package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.OrganizationCreateRequest;
import dev.kostya.ticketplatform.auth.dto.request.OrganizationUpdateRequest;
import dev.kostya.ticketplatform.auth.dto.response.OrganizationResponse;
import dev.kostya.ticketplatform.auth.entity.Organization;
import dev.kostya.ticketplatform.auth.events.OrganizationUsersAccessChangedEvent;
import dev.kostya.ticketplatform.auth.integration.VenueOwnershipProvider;
import dev.kostya.ticketplatform.auth.repositories.OrganizationRepository;
import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.common.dto.base.PageModel;
import dev.kostya.ticketplatform.common.enums.EntityStatus;
import dev.kostya.ticketplatform.common.enums.Permission;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotDeletedException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import dev.kostya.ticketplatform.common.security.AccessGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationServiceImpl implements OrganizationService {
    private final OrganizationRepository organizationRepository;
    private final ScopeRepository scopeRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AccessGuard accessGuard;
    private final VenueOwnershipProvider venueOwnershipProvider;

    @Override
    @Transactional(readOnly = true)
    public PageModel<OrganizationResponse> getAll(Pageable pageable) {
        Page<OrganizationResponse> page = organizationRepository
                .findAllByDeletedAtIsNull(pageable)
                .map(OrganizationResponse::from);
        return new PageModel<>(page);
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizationResponse getById(Long id) {
        accessGuard.requireOrganizationPermission(id, Permission.ORGANIZATION_READ);

        Organization org = organizationRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new EntityNotFoundException("Organization", id));
        return OrganizationResponse.from(org);
    }

    @Override
    @Transactional
    public OrganizationResponse create(OrganizationCreateRequest request) {
        if (organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNull(request.name())) {
            throw new ConflictException("Organization with name '" + request.name() + "' already exists");
        }

        Organization org = new Organization();
        org.setName(request.name());
        org.setDescription(request.description());

        return OrganizationResponse.from(organizationRepository.save(org));
    }

    @Override
    @Transactional
    public OrganizationResponse update(Long id, OrganizationUpdateRequest request) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Organization", id));

        if (request.name() != null) {
            if (!org.isDeleted() && organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(request.name(), id)) {
                throw new ConflictException("Organization with name '" + request.name() + "' already exists");
            }
            org.setName(request.name());
        }
        if (request.description() != null) {
            org.setDescription(request.description());
        }

        EntityStatus oldStatus = org.getStatus();
        if (request.status() != null) {
            org.setStatus(request.status());
        }

        if (org.isDeleted()) {
            return OrganizationResponse.from(org);
        }

        if (oldStatus != org.getStatus()) {
            List<Long> affectedUsers = scopeRepository.findDistinctActiveUserIdsByOrganizationId(id);

            publishUsersAccessChanged( affectedUsers );
        }

        return OrganizationResponse.from(org);
    }

    @Override
    @Transactional
    public void delete(Long id, boolean cascade) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Organization", id));

        if (org.isDeleted()) {
            return;
        }

        if (venueOwnershipProvider.hasActiveVenues(id)) {
            throw new ConflictException(
                    "Organization " + id + " has active venues and cannot be deleted."
            );
        }

        if (!cascade && scopeRepository.existsByOrganizationIdAndDeletedAtIsNull(id)) {
            throw new ConflictException(
                    "Organization " + id + " has active staff scopes. Use cascade=true to delete."
            );
        }

        List<Long> affectedUsers = scopeRepository.findDistinctActiveUserIdsByOrganizationId(id);
        UUID opId = org.markDeleted();

        if (cascade) {
            scopeRepository.softDeleteActiveByOrganizationId(id, opId, org.getDeletedAt());
        }

        publishUsersAccessChanged( affectedUsers );
    }

    @Override
    @Transactional
    public OrganizationResponse restore(Long id, boolean cascade) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Organization", id));

        if (!org.isDeleted()) {
            throw new EntityNotDeletedException("Organization", id);
        }

        if (organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNull(org.getName())) {
            throw new ConflictException("Organization with name '" + org.getName() + "' already exists");
        }

        UUID opId = org.restore();
        List<Long> affectedUsers;

        if (cascade && opId != null) {
            affectedUsers = scopeRepository.findDistinctUserIdsByDeletionOperationId(opId);
            scopeRepository.restoreByOperationId(opId, Instant.now());
        } else {
            affectedUsers = scopeRepository.findDistinctActiveUserIdsByOrganizationId(id);
        }

        publishUsersAccessChanged( affectedUsers );
        return OrganizationResponse.from(org);
    }

    private void publishUsersAccessChanged(List<Long> userIds) {
        if (!userIds.isEmpty()) {
            eventPublisher.publishEvent(
                    new OrganizationUsersAccessChangedEvent( userIds )
            );
        }
    }
}
