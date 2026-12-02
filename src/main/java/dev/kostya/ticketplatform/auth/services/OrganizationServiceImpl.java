package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.OrganizationCreateRequest;
import dev.kostya.ticketplatform.auth.dto.request.OrganizationUpdateRequest;
import dev.kostya.ticketplatform.auth.dto.response.OrganizationResponse;
import dev.kostya.ticketplatform.auth.entity.Organization;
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
    private final StaffAccessService staffAccessService;
    private final AccessGuard accessGuard;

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
        Organization org = organizationRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new EntityNotFoundException("Organization", id));

        if (request.name() != null) {
            if (organizationRepository.existsByNameIgnoreCaseAndDeletedAtIsNullAndIdNot(request.name(), id)) {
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

        if (oldStatus != org.getStatus()) {
            List<Long> affectedUsers = scopeRepository.findDistinctActiveUserIdsByOrganizationId(id);
            staffAccessService.invalidateAllAfterCommit(affectedUsers);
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

        staffAccessService.invalidateAllAfterCommit(affectedUsers);
    }

    @Override
    @Transactional
    public OrganizationResponse restore(Long id, boolean cascade) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Organization", id));

        if (!org.isDeleted()) {
            throw new EntityNotDeletedException("Organization", id);
        }

        UUID opId = org.restore();

        if (cascade && opId != null) {
            List<Long> affectedUsers = scopeRepository.findDistinctUserIdsByDeletionOperationId(opId);
            scopeRepository.restoreByOperationId(opId, Instant.now());
            staffAccessService.invalidateAllAfterCommit(affectedUsers);
        } else {
            List<Long> activeUsers = scopeRepository.findDistinctActiveUserIdsByOrganizationId(id);
            staffAccessService.invalidateAllAfterCommit(activeUsers);
        }

        return OrganizationResponse.from(org);
    }
}
