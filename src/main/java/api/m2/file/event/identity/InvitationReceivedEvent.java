package api.m2.file.event.identity;

import lombok.Builder;
import api.m2.file.domain.identity.WorkspaceRole;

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
