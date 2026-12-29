package api.m2.file.record.connections;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateConnectionRequest(@NotNull Long workspaceId, @NotBlank @Size(max = 100) String name) {
}
