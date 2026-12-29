package api.m2.file.clients.identity.requests;

public record CreateApiKeyRequest(Long workspaceId, String app, String name) {
}
