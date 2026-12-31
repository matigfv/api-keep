package api.keep.dto.sharing;

import api.keep.domain.sharing.SharePermission;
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
