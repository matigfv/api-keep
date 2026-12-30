package api.m2.file.dto.files;

import lombok.Builder;

@Builder
public record WorkspaceUsageResponse(
        long usedBytes,
        long quotaBytes
) {
}
