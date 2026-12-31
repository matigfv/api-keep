package api.keep.dto.identity;

import lombok.Builder;
import api.keep.domain.identity.InvitationStatus;
import api.keep.domain.identity.WorkspaceRole;

import java.io.Serializable;
import java.time.LocalDateTime;

@Builder
public record WorkspaceSentInvitationDTO(
        Long id,
        Long workspaceId,
        String workspaceName,
        String invitedUserEmail,
        InvitationStatus status,
        WorkspaceRole role,
        LocalDateTime createdAt) implements Serializable {
}
