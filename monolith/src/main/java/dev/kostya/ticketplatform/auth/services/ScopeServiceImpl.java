package dev.kostya.ticketplatform.auth.services;

import dev.kostya.ticketplatform.auth.dto.request.ScopeAssignRequest;
import dev.kostya.ticketplatform.auth.dto.response.ScopeResponse;
import dev.kostya.ticketplatform.auth.entity.Organization;
import dev.kostya.ticketplatform.auth.entity.Scope;
import dev.kostya.ticketplatform.auth.entity.User;
import dev.kostya.ticketplatform.auth.events.ScopeDomainEvent;
import dev.kostya.ticketplatform.auth.events.UserDomainEvent;
import dev.kostya.ticketplatform.auth.integration.VenueOwnershipProvider;
import dev.kostya.ticketplatform.auth.repositories.OrganizationRepository;
import dev.kostya.ticketplatform.auth.repositories.ScopeRepository;
import dev.kostya.ticketplatform.auth.repositories.UserRepository;
import dev.kostya.ticketplatform.common.enums.Role;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.exception.BadRequestException;
import dev.kostya.ticketplatform.common.exception.ConflictException;
import dev.kostya.ticketplatform.common.exception.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ScopeServiceImpl implements ScopeService {
    private final ScopeRepository scopeRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final VenueOwnershipProvider venueOwnershipProvider;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public List<ScopeResponse> getUserScopes(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new EntityNotFoundException("User", userId);
        }
        return scopeRepository.findAllActiveByUserId(userId).stream()
                .map(ScopeResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public ScopeResponse assignScope(Long userId, ScopeAssignRequest request) {
        User user = userRepository.findById(userId)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new EntityNotFoundException("User", userId));

        validateAssignmentRules(user.getRole(), request.scopedRole(), request.venueId());

        Organization org = organizationRepository.findByIdAndDeletedAtIsNull(request.organizationId())
                .orElseThrow(() -> new EntityNotFoundException("Organization", request.organizationId()));

        if (request.venueId() != null) {
            verifyVenueBelongsToOrganization(request.venueId(), org.getId());
            if (scopeRepository.existsByUserIdAndOrganizationIdAndVenueIdAndScopedRoleAndDeletedAtIsNull(
                    userId, org.getId(), request.venueId(), request.scopedRole())) {
                throw new ConflictException("This venue scope is already assigned to user " + userId);
            }
        } else {
            if (scopeRepository.existsByUserIdAndOrganizationIdAndVenueIdIsNullAndScopedRoleAndDeletedAtIsNull(
                    userId, org.getId(), request.scopedRole())) {
                throw new ConflictException("This organization scope is already assigned to user " + userId);
            }
        }

        Scope scope = new Scope();
        scope.setUser(user);
        scope.setOrganization(org);
        scope.setVenueId(request.venueId());
        scope.setScopedRole(request.scopedRole());

        Scope saved = scopeRepository.save(scope);

        eventPublisher.publishEvent(
                new ScopeDomainEvent.Assigned( userId )
        );

        return ScopeResponse.from(saved);
    }

    @Override
    @Transactional
    public void revokeScope(Long userId, Long scopeId) {
        Scope scope = scopeRepository.findByIdAndDeletedAtIsNull(scopeId)
                .orElseThrow(() -> new EntityNotFoundException("Scope", scopeId));

        if (!Objects.equals(scope.getUserId(), userId)) {
            throw new EntityNotFoundException("Scope", scopeId);
        }

        scope.markDeleted();

        eventPublisher.publishEvent(
                new ScopeDomainEvent.Revoked( userId )
        );
    }

    private void validateAssignmentRules(Role userRole, ScopedRole scopedRole, Long venueId) {
        if (userRole != Role.ROLE_STAFF) {
            throw new BadRequestException("Scopes can only be assigned to ROLE_STAFF users");
        }
        if (scopedRole.isVenueRequired() && venueId == null) {
            throw new BadRequestException("Role " + scopedRole + " requires a specific venueId");
        }
    }

    private void verifyVenueBelongsToOrganization(Long venueId, Long organizationId) {
        Long ownerOrgId = venueOwnershipProvider.findActiveVenueOrganizationId(venueId)
                .orElseThrow(() -> new EntityNotFoundException("Venue", venueId));

        if (!Objects.equals(ownerOrgId, organizationId)) {
            throw new BadRequestException(
                    "Venue " + venueId + " does not belong to organization " + organizationId
            );
        }
    }
}
