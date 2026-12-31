package api.m2.file.application.sharing;

import api.m2.file.application.files.FileActivityLogService;
import api.m2.file.application.files.FileMembershipGuard;
import api.m2.file.application.identity.UserService;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.shared.EventType;
import api.m2.file.domain.files.FileActivityAction;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.shared.exception.EntityAlreadyExistsException;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.dto.sharing.CreateUserFileShareRequest;
import api.m2.file.dto.sharing.UpdateUserFileShareRequest;
import api.m2.file.dto.sharing.UserFileShareResponse;
import api.m2.file.event.sharing.UserFileShareEvent;
import api.m2.file.domain.sharing.UserFileShareRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class UserSharingService {

    private final UserFileShareRepository userFileShareRepository;
    private final FileMembershipGuard fileMembershipGuard;
    private final UserService userService;
    private final UserFileShareMapper userFileShareMapper;
    private final FileActivityLogService fileActivityLogService;
    private final ApplicationEventPublisher eventPublisher;

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(rollbackFor = Exception.class)
    public UserFileShareResponse shareWithUser(CreateUserFileShareRequest request) {
        var owner = userService.getMe();
        FileEntity file = fileMembershipGuard.requireFileWithMembership(request.fileId(), owner.id());

        var targetUser = userService.lookupUserByEmail(request.email());

        if (targetUser.id().equals(owner.id())) {
            throw new BusinessException("No podés compartir un archivo con vos mismo");
        }

        if (userFileShareRepository.existsByFileIdAndSharedWithUserId(request.fileId(), targetUser.id())) {
            throw new EntityAlreadyExistsException(
                    "El archivo ya está compartido con '" + request.email() + "'");
        }

        UserFileShare share = UserFileShare.builder()
                .fileId(file.getId())
                .sharedWithUserId(targetUser.id())
                .sharedWithEmail(targetUser.email())
                .permission(request.permission())
                .expiresAt(request.expiresAt())
                .createdBy(owner.id())
                .build();

        userFileShareRepository.save(share);
        fileActivityLogService.record(file.getId(), file.getWorkspaceId(), FileActivityAction.SHARED,
                file.getName(), owner.id(), owner.email(), "con '" + targetUser.email() + "'");
        eventPublisher.publishEvent(UserFileShareEvent.builder()
                .shareId(share.getId())
                .fileId(file.getId())
                .fileName(file.getName())
                .sharedWithEmail(targetUser.email())
                .sharedByEmail(owner.email())
                .permission(share.getPermission())
                .expiresAt(share.getExpiresAt())
                .eventType(EventType.USER_FILE_SHARED)
                .build());

        return userFileShareMapper.toResponse(share);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(rollbackFor = Exception.class)
    public UserFileShareResponse updateShare(Long shareId, UpdateUserFileShareRequest request) {
        UserFileShare share = userFileShareRepository.findById(shareId)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el share con id " + shareId));

        fileMembershipGuard.requireFileWithMembership(share.getFileId(), userService.getMe().id());

        share.setPermission(request.permission());
        if (!Objects.equals(share.getExpiresAt(), request.expiresAt())) {
            share.setExpiryReminderSentAt(null);
        }
        share.setExpiresAt(request.expiresAt());
        userFileShareRepository.save(share);

        return userFileShareMapper.toResponse(share);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<UserFileShareResponse> getShares(Long fileId) {
        fileMembershipGuard.requireFileWithMembership(fileId, userService.getMe().id());

        return userFileShareRepository.findByFileId(fileId).stream()
                .map(userFileShareMapper::toResponse)
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(rollbackFor = Exception.class)
    public void revokeShare(Long shareId) {
        var actor = userService.getMe();
        UserFileShare share = userFileShareRepository.findById(shareId)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el share con id " + shareId));

        FileEntity file = fileMembershipGuard.requireFileWithMembership(share.getFileId(), actor.id());

        userFileShareRepository.delete(share);
        fileActivityLogService.record(file.getId(), file.getWorkspaceId(), FileActivityAction.UNSHARED,
                file.getName(), actor.id(), actor.email(), "con '" + share.getSharedWithEmail() + "'");
    }
}
