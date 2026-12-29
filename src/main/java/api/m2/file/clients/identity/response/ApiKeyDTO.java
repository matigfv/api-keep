package api.m2.file.clients.identity.response;

public record ApiKeyDTO(Long id, Long workspaceId, String app, String name, String prefix) {
}
