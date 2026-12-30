package api.m2.file.dto.identity;

public record CreateApiKeyRequest(Long workspaceId, String app, String name) {
}
