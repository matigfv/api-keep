package api.m2.file.dto.files;

import api.m2.file.domain.files.FileType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;

@Builder
public record FileDTO(
        String id,
        String name,
        List<FileDTO> children,
        Metadata metadata
) {

    @Builder
    public record Metadata(
            Long size,
            LocalDateTime lastModified,
            LocalDateTime createdAt,
            FileType type,
            String contentType,
            String checksum,
            boolean favorite,
            LocalDateTime lastAccessedAt,
            String folderColor,
            String folderIcon,
            int sharedWithUserCount,
            LocalDate expiresOn
    ) {
    }
}
