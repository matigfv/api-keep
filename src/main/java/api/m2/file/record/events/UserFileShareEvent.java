package api.m2.file.record.events;

import api.m2.file.enums.EventType;
import api.m2.file.enums.SharePermission;

import java.time.LocalDateTime;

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
