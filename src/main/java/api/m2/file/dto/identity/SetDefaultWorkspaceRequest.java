package api.m2.file.dto.identity;

import lombok.Builder;
import jakarta.validation.constraints.NotNull;

@Builder
public record SetDefaultWorkspaceRequest(
        @NotNull(message = "El id del workspace es requerido")
        Long workspaceId) {
}
