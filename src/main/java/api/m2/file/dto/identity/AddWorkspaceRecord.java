package api.m2.file.dto.identity;

import jakarta.validation.constraints.NotBlank;

public record AddWorkspaceRecord(
        @NotBlank(message = "El nombre del workspace es requerido")
        String description) {
}
