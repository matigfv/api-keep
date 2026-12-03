package api.m2.file.record;

import api.m2.file.enums.FileType;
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
