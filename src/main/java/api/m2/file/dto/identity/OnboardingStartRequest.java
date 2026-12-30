package api.m2.file.dto.identity;

import java.util.List;

public record OnboardingStartRequest(UserToAdd user, List<AddWorkspaceRecord> workspaces) {
}
