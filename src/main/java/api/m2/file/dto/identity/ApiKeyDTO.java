package api.m2.file.dto.identity;

public record ApiKeyDTO(Long id, Long workspaceId, String app, String name, String prefix) {
}
