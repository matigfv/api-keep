package api.m2.file.dto.identity;

import lombok.Builder;
import jakarta.validation.constraints.NotNull;

@Builder
public record AcceptRejectInvitationDTO(
        @NotNull(message = "El id de la invitación es requerido")
        Long id,
        boolean status) {
}
