package api.m2.file.dto.sharing;

import api.m2.file.domain.sharing.SharePermission;
import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record UserFileShareResponse(
        Long id,
        Long fileId,
        Long sharedWithUserId,
        String sharedWithEmail,
        SharePermission permission,
        LocalDateTime expiresAt,
        LocalDateTime createdAt
) {
}
