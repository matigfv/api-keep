package api.m2.file.record.connections;

import api.m2.file.enums.SharePermission;
import jakarta.validation.constraints.NotNull;

public record ShareWithConnectionRequest(@NotNull Long workspaceId, @NotNull Long folderId,
                                         @NotNull SharePermission permission) {
}
