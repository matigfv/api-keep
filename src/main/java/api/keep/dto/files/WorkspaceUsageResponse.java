package api.keep.dto.files;

import lombok.Builder;

@Builder
public record WorkspaceUsageResponse(
        long usedBytes,
        long quotaBytes
) {
}
