package api.keep.dto.files;

import api.keep.domain.files.FileType;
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
