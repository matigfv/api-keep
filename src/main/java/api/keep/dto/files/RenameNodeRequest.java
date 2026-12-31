package api.keep.dto.files;

import jakarta.validation.constraints.NotBlank;

public record RenameNodeRequest(
        @NotBlank(message = "El nombre es requerido")
        String name) {
}
