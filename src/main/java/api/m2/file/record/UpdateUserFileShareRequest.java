package api.m2.file.record;

import api.m2.file.enums.SharePermission;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public record UpdateUserFileShareRequest(
        @NotNull(message = "El permiso es requerido")
        SharePermission permission,
        LocalDateTime expiresAt) {
}
