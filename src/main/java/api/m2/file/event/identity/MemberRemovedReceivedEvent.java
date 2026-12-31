package api.m2.file.event.identity;

import lombok.Builder;
import java.time.LocalDateTime;

@Builder
public record MemberRemovedReceivedEvent(
        Long workspaceId,
        String workspaceName,
        String removedByEmail,
        String removedUserEmail,
        LocalDateTime removedAt) {
}
