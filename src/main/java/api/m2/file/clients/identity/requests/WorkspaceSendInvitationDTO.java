package api.m2.file.clients.identity.requests;

import api.m2.file.enums.WorkspaceRole;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record WorkspaceSendInvitationDTO(
        Long workspaceId,
        List<String> emails,
        @NotNull(message = "El rol es requerido")
        WorkspaceRole role) {
}
