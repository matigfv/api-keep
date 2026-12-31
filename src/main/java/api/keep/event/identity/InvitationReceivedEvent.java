package api.keep.event.identity;

import lombok.Builder;
import api.keep.domain.identity.WorkspaceRole;

import java.time.LocalDateTime;

@Builder
public record InvitationReceivedEvent(
        Long invitationId,
        Long workspaceId,
        String workspaceName,
        String invitedByEmail,
        String invitedUserEmail,
        WorkspaceRole role,
        LocalDateTime createdAt) {
}
