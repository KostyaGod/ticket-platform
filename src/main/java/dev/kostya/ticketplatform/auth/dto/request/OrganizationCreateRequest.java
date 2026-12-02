package dev.kostya.ticketplatform.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrganizationCreateRequest(
        @NotBlank(message = "Organization name is required")
        @Size(max = 255, message = "Name must not exceed 255 characters")
        String name,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description
) {
    public OrganizationCreateRequest {
        name = name == null ? null : name.trim();
        description = description == null ? null : description.trim();
    }
}
