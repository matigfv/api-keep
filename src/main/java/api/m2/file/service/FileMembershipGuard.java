package api.m2.file.service;

import api.m2.file.entity.FileEntity;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.repository.FileRepository;
import api.m2.file.service.workspace.WorkspaceService;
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
