package api.m2.file.dto.files;

import api.m2.file.domain.files.FileActivityAction;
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
