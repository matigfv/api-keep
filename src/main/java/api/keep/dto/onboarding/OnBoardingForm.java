package api.keep.dto.onboarding;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public record OnBoardingForm(
        List<MultipartFile> filesToAdd,
        Long existingDefaultWorkspaceId,
        List<String> workspacesToAdd) {
}
