package api.keep.dto.connections;

import lombok.Builder;
import api.keep.domain.sharing.SharePermission;
import jakarta.validation.constraints.NotNull;

@Builder
public record ShareWithConnectionRequest(@NotNull Long workspaceId, @NotNull Long folderId,
                                         @NotNull SharePermission permission) {
}
