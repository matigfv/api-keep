package api.keep.dto.connections;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateConnectionRequest(@NotNull Long workspaceId, @NotBlank @Size(max = 100) String name) {
}
