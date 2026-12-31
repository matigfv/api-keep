package api.m2.file.dto.identity;

import lombok.Builder;
@Builder
public record CreateApiKeyRequest(Long workspaceId, String app, String name) {
}
