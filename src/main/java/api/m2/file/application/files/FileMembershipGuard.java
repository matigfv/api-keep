package api.m2.file.application.files;

import api.m2.file.domain.files.FileEntity;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.application.identity.WorkspaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FileMembershipGuard {

    private final FileRepository fileRepository;
    private final WorkspaceService workspaceService;

    public FileEntity requireFileWithMembership(Long fileId, Long userId) {
        FileEntity file = fileRepository.findById(fileId)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el archivo con id " + fileId));
        workspaceService.verifyUserIsMemberOfWorkspace(file.getWorkspaceId(), userId);
        return file;
    }
}
