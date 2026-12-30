package api.m2.file.dto.files;

import api.m2.file.domain.files.FileType;
import java.util.List;
import lombok.Builder;

@Builder
public record FileSearchResult(
        String id,
        String name,
        FileType type,
        String parentId,
        List<String> path
) {
}
