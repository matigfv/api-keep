package api.m2.file.clients.identity.response;

public record ApiKeyIdentity(Long id, Long workspaceId, String app, String name, Long createdBy) {
}
