package api.keep.dto.identity;

import java.util.List;

public record OnboardingStartResponse(UserMe user, List<WorkspaceAdded> workspaces) {
}
