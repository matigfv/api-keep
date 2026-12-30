package api.m2.file.application.files;

import api.m2.file.application.identity.WorkspaceService;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.sharing.SharePermission;
import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.shared.exception.PermissionDeniedException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class FileAccess {

    private static final Set<SharePermission> READ_GRANTING_PERMISSIONS =
            EnumSet.of(SharePermission.READ, SharePermission.READ_WRITE);
    private static final Set<SharePermission> WRITE_GRANTING_PERMISSIONS =
            EnumSet.of(SharePermission.WRITE, SharePermission.READ_WRITE);

    private final FileRepository fileRepository;
    private final UserFileShareRepository userFileShareRepository;
    private final WorkspaceService workspaceService;

    private void verifyAccess(FileEntity file, Long userId, Set<SharePermission> permissionsGrantingAccess) {
        try {
            workspaceService.verifyUserIsMemberOfWorkspace(file.getWorkspaceId(), userId);
        } catch (PermissionDeniedException nativeAccessDenied) {
            if (!hasUserShareAccess(file, userId, permissionsGrantingAccess)) {
                throw nativeAccessDenied;
            }
        }
    }

    private boolean hasUserShareAccess(FileEntity file, Long userId, Set<SharePermission> permissionsGrantingAccess) {
        LocalDateTime now = LocalDateTime.now();
        FileEntity current = file;
        while (current != null) {
            boolean grantsAccess = userFileShareRepository.findByFileIdAndSharedWithUserId(current.getId(), userId)
                    .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(now))
                    .map(UserFileShare::getPermission)
                    .filter(permissionsGrantingAccess::contains)
                    .isPresent();

            if (grantsAccess) {
                return true;
            }

            current = current.getParentId() != null
                    ? fileRepository.findById(current.getParentId()).orElse(null)
                    : null;
        }
        return false;
    }

    private void verifyReadAccess(FileEntity file, Long userId) {
        verifyAccess(file, userId, READ_GRANTING_PERMISSIONS);
    }

    public void verifyWriteAccess(FileEntity file, Long userId) {
        verifyAccess(file, userId, WRITE_GRANTING_PERMISSIONS);
    }

    public FileEntity requireWithReadAccess(Long id, Long userId) {
        FileEntity file = fileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el archivo con id " + id));
        verifyReadAccess(file, userId);
        return file;
    }

    public FileEntity requireWithWriteAccess(Long id, Long userId) {
        FileEntity file = fileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el archivo con id " + id));
        verifyWriteAccess(file, userId);
        return file;
    }

    public static FileEntity requireNotTrashed(FileEntity file) {
        if (file.getDeletedAt() != null) {
            throw new EntityNotFoundException("No se encontró el archivo con id " + file.getId());
        }
        return file;
    }
}
