package api.keep.application.files;

import api.keep.domain.files.FileEntity;
import api.keep.shared.exception.EntityNotFoundException;
import api.keep.domain.files.FileRepository;
import api.keep.application.identity.WorkspaceService;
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
