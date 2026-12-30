package api.m2.file.dto.connections;

import api.m2.file.domain.sharing.SharePermission;
import jakarta.validation.constraints.NotNull;

public record ShareWithConnectionRequest(@NotNull Long workspaceId, @NotNull Long folderId,
                                         @NotNull SharePermission permission) {
}
