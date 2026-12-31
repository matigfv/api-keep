package api.m2.file.dto.identity;

import lombok.Builder;
import java.util.List;

@Builder
public record UserMe(
        Long id,
        String email,
        String givenName,
        String familyName,
        String userType,
        Metadata metadata
) {
    @Builder
    public record Metadata(
            boolean isFirstLogin,
            boolean hasSeenTour,
            List<String> userRole,
            Long defaultWorkspaceId
    ) { }
}
