package api.m2.file.clients.identity.requests;

import jakarta.validation.constraints.NotNull;

public record SetDefaultWorkspaceRequest(
        @NotNull(message = "El id del workspace es requerido")
        Long workspaceId) {
}
