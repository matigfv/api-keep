package api.m2.file.dto.identity;

import lombok.Builder;
@Builder
public record ApiKeyDTO(Long id, Long workspaceId, String app, String name, String prefix) {
}
