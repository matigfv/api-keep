package api.m2.file.service;

import api.m2.file.entity.AppFileShare;
import api.m2.file.entity.FileEntity;
import api.m2.file.enums.FileActivityAction;
import api.m2.file.enums.FileType;
import api.m2.file.events.FileSharedEvent;
import api.m2.file.exceptions.BusinessException;
import api.m2.file.exceptions.EntityAlreadyExistsException;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.record.CreateFileShareRequest;
import api.m2.file.record.FileShareResponse;
import api.m2.file.record.SharedFolderResponse;
import api.m2.file.repository.AppFileShareRepository;
import api.m2.file.repository.FileRepository;
import api.m2.file.service.api.ApiRegistry;
import api.m2.file.service.workspace.WorkspaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SharingService {

    private final AppFileShareRepository fileShareRepository;
    private final FileMembershipGuard fileMembershipGuard;
    private final UserService userService;
    private final ApiRegistry apiRegistry;
    private final FileShareEventPublisher fileShareEventPublisher;
    private final FileActivityLogService fileActivityLogService;
    private final FileRepository fileRepository;
    private final WorkspaceService workspaceService;

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(rollbackFor = Exception.class)
    public FileShareResponse shareFile(CreateFileShareRequest request) {
        var owner = userService.getMe();
        FileEntity file = fileMembershipGuard.requireFileWithMembership(request.fileId(), owner.id());

        Long apiId = apiRegistry.idOf(request.apiName())
                .orElseThrow(() -> new BusinessException("La api '" + request.apiName() + "' no está registrada"));

        if (fileShareRepository.existsByFileIdAndApiId(request.fileId(), apiId)) {
            throw new EntityAlreadyExistsException(
                    "El archivo ya está compartido con la api '" + request.apiName() + "'");
        }

        AppFileShare share = AppFileShare.builder()
                .fileId(file.getId())
                .apiId(apiId)
                .permission(request.permission())
                .createdBy(owner.id())
                .build();

        fileShareRepository.save(share);

        fileShareEventPublisher.publishFileShared(new FileSharedEvent(
                file.getId(), file.getName(), request.apiName(), share.getPermission(), owner.id()));
        fileActivityLogService.record(file.getId(), file.getWorkspaceId(), FileActivityAction.SHARED,
                file.getName(), owner.id(), owner.email(), "con la api '" + request.apiName() + "'");

        return toResponse(share);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<FileShareResponse> getShares(Long fileId) {
        fileMembershipGuard.requireFileWithMembership(fileId, userService.getMe().id());

        return fileShareRepository.findByFileId(fileId).stream()
                .map(this::toResponse)
                .toList();
    }

    public List<SharedFolderResponse> getSharedFolders(String apiName, Long workspaceId) {
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, userService.getMe().id());

        return apiRegistry.idOf(apiName).map(fileShareRepository::findByApiId).orElseGet(List::of).stream()
                .flatMap(share -> fileRepository.findById(share.getFileId())
                        .filter(file -> file.getType() == FileType.FOLDER
                                && file.getDeletedAt() == null
                                && file.getWorkspaceId().equals(workspaceId))
                        .map(folder -> new SharedFolderResponse(
                                folder.getId(), folder.getName(), pathOf(folder), share.getPermission()))
                        .stream())
                .toList();
    }

    private FileShareResponse toResponse(AppFileShare share) {
        return FileShareResponse.builder()
                .id(share.getId())
                .fileId(share.getFileId())
                .apiName(apiRegistry.nameOf(share))
                .permission(share.getPermission())
                .createdAt(share.getCreatedAt())
                .build();
    }

    private String pathOf(FileEntity folder) {
        String path = "";
        FileEntity current = folder;
        while (current != null && current.getParentId() != null) {
            path = "/" + current.getName() + path;
            current = fileRepository.findById(current.getParentId()).orElse(null);
        }
        return path.isEmpty() ? "/" : path;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(rollbackFor = Exception.class)
    public void revokeShare(Long shareId) {
        var actor = userService.getMe();
        AppFileShare share = fileShareRepository.findById(shareId)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el share con id " + shareId));

        FileEntity file = fileMembershipGuard.requireFileWithMembership(share.getFileId(), actor.id());

        fileShareRepository.delete(share);
        fileActivityLogService.record(file.getId(), file.getWorkspaceId(), FileActivityAction.UNSHARED,
                file.getName(), actor.id(), actor.email(), "con la api '" + apiRegistry.nameOf(share) + "'");
    }
}
