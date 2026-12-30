package api.m2.file.event.identity;

import java.time.LocalDateTime;

public record InvitationAcceptedReceivedEvent(
        Long invitationId,
        Long workspaceId,
        String workspaceName,
        String acceptedByEmail,
        LocalDateTime acceptedAt) {
}
