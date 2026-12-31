package api.m2.file.dto.connections;

import lombok.Builder;
import api.m2.file.domain.sharing.SharePermission;
import jakarta.validation.constraints.NotNull;

@Builder
public record ShareWithConnectionRequest(@NotNull Long workspaceId, @NotNull Long folderId,
                                         @NotNull SharePermission permission) {
}
