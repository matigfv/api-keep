package api.m2.file.dto.identity;

import lombok.Builder;
import api.m2.file.domain.identity.WorkspaceRole;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@Builder
public record WorkspaceSendInvitationDTO(
        Long workspaceId,
        List<String> emails,
        @NotNull(message = "El rol es requerido")
        WorkspaceRole role) {
}
