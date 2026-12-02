package dev.kostya.ticketplatform.auth.dto.response;

import dev.kostya.ticketplatform.auth.entity.Organization;
import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;

public record OrganizationResponse(
        Long id,
        String name,
        String description,
        EntityMetadata<Organization> metadata
) {
    public static OrganizationResponse from(Organization org) {
        return new OrganizationResponse(
                org.getId(),
                org.getName(),
                org.getDescription(),
                new EntityMetadata<>(org)
        );
    }
}
