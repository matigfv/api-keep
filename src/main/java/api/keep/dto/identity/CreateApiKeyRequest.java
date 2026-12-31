package api.keep.dto.identity;

import lombok.Builder;
@Builder
public record CreateApiKeyRequest(Long workspaceId, String app, String name) {
}
