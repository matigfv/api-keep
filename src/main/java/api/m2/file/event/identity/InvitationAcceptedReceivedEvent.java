package api.m2.file.event.identity;

import lombok.Builder;
import java.time.LocalDateTime;

@Builder
public record InvitationAcceptedReceivedEvent(
        Long invitationId,
        Long workspaceId,
        String workspaceName,
        String acceptedByEmail,
        LocalDateTime acceptedAt) {
}
