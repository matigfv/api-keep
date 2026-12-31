package api.m2.file.application.files;

import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.application.identity.UserService;
import api.m2.file.application.identity.WorkspaceService;
import api.m2.file.domain.files.FileActivityAction;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.FileType;
import api.m2.file.domain.files.StorageAdapter;
import api.m2.file.domain.shared.EventType;
import api.m2.file.dto.files.FileDTO;
import api.m2.file.event.files.FileTreeChangedEvent;
import api.m2.file.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class TrashService {

    private static final int TRASH_RETENTION_DAYS = 1;

    private final FileRepository fileRepository;
    private final StorageAdapter storageAdapter;
    private final UserService userService;
    private final WorkspaceService workspaceService;
    private final ApplicationEventPublisher eventPublisher;
    private final FileActivityLogService fileActivityLogService;
    private final ThumbnailService thumbnailService;
    private final FileAccess fileAccess;
    private final FileTree fileTree;
    private final FileResponses fileResponses;

    @Transactional(rollbackFor = Exception.class)
    public void deleteNode(Long id) {
        var actor = userService.getMe();
        FileEntity entity = fileAccess.requireWithWriteAccess(id, actor.id());

        if (entity.getParentId() == null) {
            throw new BusinessException("No se puede eliminar la carpeta raíz");
        }
        if (entity.getDeletedAt() != null) {
            throw new BusinessException("Ya está en la papelera");
        }

        List<FileEntity> subtree = fileTree.collectSubtree(entity, fileRepository.findByWorkspaceIdAndDeletedAtIsNull(entity.getWorkspaceId()));
        LocalDateTime now = LocalDateTime.now();
        subtree.forEach(node -> node.setDeletedAt(now));
        fileRepository.saveAll(subtree);

        FileDTO deletedNode = FileDTO.builder().id(entity.getId().toString()).name(entity.getName()).build();
        eventPublisher.publishEvent(FileTreeChangedEvent.builder()
                .workspaceId(entity.getWorkspaceId())
                .eventType(EventType.FILE_DELETED)
                .file(deletedNode)
                .build());
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.DELETED,
                entity.getName(), actor.id(), actor.email(), null);
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO restoreNode(Long id) {
        var actor = userService.getMe();
        FileEntity entity = fileAccess.requireWithWriteAccess(id, actor.id());

        if (entity.getDeletedAt() == null) {
            throw new BusinessException("El archivo no está en la papelera");
        }

        if (entity.getType() == FileType.FILE) {
            fileTree.verifyNameIsFree(entity.getParentId(), entity.getName());
        }

        List<FileEntity> subtree = fileTree.collectSubtree(entity, fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(entity.getWorkspaceId()));
        subtree.forEach(node -> node.setDeletedAt(null));
        fileRepository.saveAll(subtree);

        FileDTO response = fileResponses.toResponseNode(entity);
        eventPublisher.publishEvent(FileTreeChangedEvent.builder()
                .workspaceId(entity.getWorkspaceId())
                .eventType(EventType.FILE_ADDED)
                .file(response)
                .build());
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.RESTORED,
                entity.getName(), actor.id(), actor.email(), null);
        return response;
    }

    @Transactional(rollbackFor = Exception.class)
    public void purgeNode(Long id) {
        var actor = userService.getMe();
        FileEntity entity = fileAccess.requireWithWriteAccess(id, actor.id());

        if (entity.getDeletedAt() == null) {
            throw new BusinessException("El archivo no está en la papelera");
        }

        List<FileEntity> subtree = fileTree.collectSubtree(
                        entity, fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(entity.getWorkspaceId()))
                .stream()
                .sorted(Comparator.comparingInt((FileEntity e) -> Path.of(e.getLocation()).getNameCount()).reversed())
                .toList();

        for (FileEntity node : subtree) {
            try {
                storageAdapter.deleteIfExists(node.getLocation());
            } catch (IOException e) {
                throw new UncheckedIOException("No se pudo purgar: " + node.getLocation(), e);
            }
            thumbnailService.delete(node.getId());
            fileRepository.delete(node);
        }

        FileDTO purgedNode = FileDTO.builder().id(entity.getId().toString()).name(entity.getName()).build();
        eventPublisher.publishEvent(FileTreeChangedEvent.builder()
                .workspaceId(entity.getWorkspaceId())
                .eventType(EventType.FILE_DELETED)
                .file(purgedNode)
                .build());
    }

    public List<FileDTO> listTrash(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        return fileResponses.toResponseNodes(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(workspaceId));
    }

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
    @Transactional(rollbackFor = Exception.class)
    public void purgeExpiredTrash() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(TRASH_RETENTION_DAYS);
        List<FileEntity> expired = fileRepository.findByDeletedAtBefore(cutoff).stream()
                .sorted(Comparator.comparingInt((FileEntity e) -> Path.of(e.getLocation()).getNameCount()).reversed())
                .toList();

        if (expired.isEmpty()) {
            return;
        }
        log.info("Purgando {} elementos de la papelera con más de {} día(s)", expired.size(), TRASH_RETENTION_DAYS);

        for (FileEntity entity : expired) {
            try {
                storageAdapter.deleteIfExists(entity.getLocation());
            } catch (IOException e) {
                log.warn("No se pudo purgar '{}' del disco, se reintentará en el próximo ciclo", entity.getLocation(), e);
                continue;
            }
            thumbnailService.delete(entity.getId());
            fileRepository.delete(entity);
        }
    }
}
