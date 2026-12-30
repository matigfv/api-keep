package api.m2.file.dto.identity;

public record ApiKeyIdentity(Long id, Long workspaceId, String app, String name, Long createdBy) {
}
