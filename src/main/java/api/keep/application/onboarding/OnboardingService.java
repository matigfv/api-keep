package api.keep.application.onboarding;

import api.keep.application.identity.port.IdentityClient;
import api.keep.dto.identity.AddWorkspaceRecord;
import api.keep.dto.identity.OnboardingStartRequest;
import api.keep.dto.identity.UserMe;
import api.keep.dto.identity.WorkspaceAdded;
import api.keep.dto.files.UploadedFile;
import api.keep.domain.settings.UserSettingKey;
import api.keep.dto.onboarding.OnBoardingForm;
import api.keep.application.files.FileBrowseService;
import api.keep.application.files.FileUploadService;
import api.keep.application.identity.UserService;
import api.keep.application.settings.UserSettingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class OnboardingService {
    private static final String DEFAULT_WORKSPACE_NAME = "DEFAULT";

    private final IdentityClient identityClient;
    private final FileBrowseService fileBrowseService;
    private final FileUploadService fileUploadService;
    private final UserService userService;
    private final UserSettingService userSettingService;

    @Transactional(rollbackFor = Exception.class)
    public void finish(@Valid OnBoardingForm onBoardingForm) {
        var userToAdd = userService.buildUserToAdd();

        List<String> namesToCreate = onBoardingForm.workspacesToAdd() == null
                ? List.of()
                : onBoardingForm.workspacesToAdd().stream().filter(Objects::nonNull).toList();
        boolean needsNewWorkspace = !namesToCreate.isEmpty() || onBoardingForm.existingDefaultWorkspaceId() == null;

        UserMe owner;
        List<WorkspaceAdded> created;
        if (needsNewWorkspace) {
            var workspacesToAdd = (namesToCreate.isEmpty() ? List.of(DEFAULT_WORKSPACE_NAME) : namesToCreate)
                    .stream().map(name -> AddWorkspaceRecord.builder().description(name).build()).toList();
            var result = identityClient.startOnboarding(OnboardingStartRequest.builder()
                    .user(userToAdd)
                    .workspaces(workspacesToAdd)
                    .build());
            owner = result.user();
            created = result.workspaces();
        } else {
            owner = identityClient.createLogInUser(userToAdd);
            created = List.of();
        }

        Long defaultWorkspaceId = onBoardingForm.existingDefaultWorkspaceId() != null
                ? onBoardingForm.existingDefaultWorkspaceId()
                : created.getFirst().id();

        userSettingService.upsertForUser(owner.id(), UserSettingKey.DEFAULT_WORKSPACE, defaultWorkspaceId);
        userSettingService.pushDefaultToIdentity(defaultWorkspaceId);

        fileBrowseService.getPersonalFolder(defaultWorkspaceId);
        if (onBoardingForm.filesToAdd() != null) {
            onBoardingForm.filesToAdd().forEach(file -> fileUploadService.uploadFile(defaultWorkspaceId, null, UploadedFile.of(file)));
        }

        identityClient.changeUserFirstLoginStatus(owner.id());
    }

    public void markTourAsSeen() {
        identityClient.markTourAsSeen();
    }
}
