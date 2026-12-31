package api.m2.file.event.sharing;

import lombok.Builder;
import api.m2.file.domain.shared.EventType;
import api.m2.file.domain.sharing.SharePermission;

import java.time.LocalDateTime;

@Builder
public record UserFileShareEvent(
        Long shareId,
        Long fileId,
        String fileName,
        String sharedWithEmail,
        String sharedByEmail,
        SharePermission permission,
        LocalDateTime expiresAt,
        EventType eventType) {
}
