package api.m2.file.dto.identity;

import lombok.Builder;
import api.m2.file.domain.identity.InvitationStatus;
import api.m2.file.domain.identity.WorkspaceRole;

import java.io.Serializable;
import java.time.LocalDateTime;

@Builder
public record WorkspaceInvitationDTO(
        Long id,
        Long workspaceId,
        String workspaceName,
        String invitedByEmail,
        InvitationStatus status,
        WorkspaceRole role,
        LocalDateTime createdAt) implements Serializable {
}
