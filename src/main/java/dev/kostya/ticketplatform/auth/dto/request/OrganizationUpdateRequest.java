package dev.kostya.ticketplatform.auth.dto.request;

import dev.kostya.ticketplatform.common.enums.EntityStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OrganizationUpdateRequest(
        @Size(max = 255, message = "Name must not exceed 255 characters")
        @Pattern(regexp = ".*\\S.*", message = "Name must not be blank")
        String name,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description,

        EntityStatus status
) {
    public OrganizationUpdateRequest {
        name = name == null ? null : name.trim();
        description = description == null ? null : description.trim();
    }
}
