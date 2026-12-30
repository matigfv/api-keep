package api.m2.file.dto.identity;

import jakarta.validation.constraints.NotNull;

public record SetDefaultWorkspaceRequest(
        @NotNull(message = "El id del workspace es requerido")
        Long workspaceId) {
}
