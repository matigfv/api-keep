package api.m2.file.events;

import api.m2.file.enums.WorkspaceRole;

import java.time.LocalDateTime;

public record InvitationReceivedEvent(
        Long invitationId,
        Long workspaceId,
        String workspaceName,
        String invitedByEmail,
        String invitedUserEmail,
        WorkspaceRole role,
        LocalDateTime createdAt) {
}
