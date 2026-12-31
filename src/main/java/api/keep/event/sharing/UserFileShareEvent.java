package api.keep.event.sharing;

import lombok.Builder;
import api.keep.domain.shared.EventType;
import api.keep.domain.sharing.SharePermission;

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
