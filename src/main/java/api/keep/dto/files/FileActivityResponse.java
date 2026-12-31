package api.keep.dto.files;

import api.keep.domain.files.FileActivityAction;
import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record FileActivityResponse(
        Long id,
        FileActivityAction action,
        Long actorUserId,
        String actorEmail,
        String fileName,
        String detail,
        LocalDateTime createdAt
) {
}
