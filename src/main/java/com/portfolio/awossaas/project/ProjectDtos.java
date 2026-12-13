package com.portfolio.awossaas.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ProjectDtos {

    private ProjectDtos() {
    }

    public record ProjectRequest(
            @NotBlank @Size(max = 255) String name,
            @Size(max = 5000) String description,
            /** Opcional: ACTIVE (padrão) ou ARCHIVED. */
            ProjectStatus status) {
    }

    public record ProjectResponse(UUID id, String name, String description, ProjectStatus status,
                                  UUID createdBy, Instant createdAt, Instant updatedAt) {
        public static ProjectResponse from(Project p) {
            return new ProjectResponse(p.getId(), p.getName(), p.getDescription(), p.getStatus(),
                    p.getCreatedBy(), p.getCreatedAt(), p.getUpdatedAt());
        }
    }
}
