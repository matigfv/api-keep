package api.keep.dto.sharing;

import lombok.Builder;
import api.keep.domain.sharing.SharePermission;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

@Builder
public record UpdateUserFileShareRequest(
        @NotNull(message = "El permiso es requerido")
        SharePermission permission,
        LocalDateTime expiresAt) {
}
