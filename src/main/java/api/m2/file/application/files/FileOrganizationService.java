package api.m2.file.application.files;

import api.m2.file.application.files.ocr.ExpiryDateFinder;
import api.m2.file.application.identity.UserService;
import api.m2.file.domain.files.FileActivityAction;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.FileType;
import api.m2.file.domain.files.StorageAdapter;
import api.m2.file.domain.shared.EventType;
import api.m2.file.dto.files.ExpirySuggestion;
import api.m2.file.dto.files.FileDTO;
import api.m2.file.event.files.FileTreeChangedEvent;
import api.m2.file.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class FileOrganizationService {

    private final FileRepository fileRepository;
    private final StorageAdapter storageAdapter;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;
    private final FileActivityLogService fileActivityLogService;
    private final FileAccess fileAccess;
    private final FileTree fileTree;
    private final FileResponses fileResponses;

    @Transactional(rollbackFor = Exception.class)
    public FileDTO renameNode(Long id, String name) {
        var actor = userService.getMe();
        FileEntity entity = FileAccess.requireNotTrashed(fileAccess.requireWithWriteAccess(id, actor.id()));

        if (entity.getParentId() == null) {
            throw new BusinessException("No se puede renombrar la carpeta raíz");
        }

        String oldName = entity.getName();
        String newName = Path.of(name).getFileName().toString();
        Path oldLocation = Path.of(entity.getLocation());
        Path newLocation = fileTree.validateWithinBasePath(oldLocation.resolveSibling(newName));

        if (storageAdapter.exists(newLocation.toString())) {
            throw new BusinessException("Ya existe un archivo con el nombre '" + newName + "' en ese destino");
        }

        try {
            storageAdapter.move(oldLocation.toString(), newLocation.toString());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo renombrar: " + oldLocation, e);
        }

        LocalDateTime now = LocalDateTime.now();
        entity.setName(newName);
        entity.setLocation(newLocation.toString());
        entity.setUpdatedAt(now);

        if (entity.getType() == FileType.FOLDER) {
            relocateDescendants(entity, oldLocation, newLocation, now);
        }

        fileRepository.save(entity);

        FileDTO response = fileResponses.toResponseNode(entity);
        eventPublisher.publishEvent(FileTreeChangedEvent.builder()
                .workspaceId(entity.getWorkspaceId())
                .eventType(EventType.FILE_UPDATED)
                .file(response)
                .build());
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.RENAMED,
                newName, actor.id(), actor.email(), "de '" + oldName + "'");
        return response;
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO moveNode(Long id, Long newParentId) {
        var owner = userService.getMe();
        FileEntity entity = FileAccess.requireNotTrashed(fileAccess.requireWithWriteAccess(id, owner.id()));

        if (entity.getParentId() == null) {
            throw new BusinessException("No se puede mover la carpeta raíz");
        }

        if (Objects.equals(entity.getParentId(), newParentId)) {
            return fileResponses.toResponseNode(entity);
        }

        if (newParentId != null && (newParentId.equals(entity.getId())
                || fileTree.isDescendant(entity.getId(), newParentId, FileTree.groupByParentId(fileTree.allNodes(entity.getWorkspaceId()))))) {
            throw new BusinessException("No se puede mover una carpeta dentro de sí misma o de una subcarpeta suya");
        }

        FileEntity newParent = fileTree.resolveParent(entity.getWorkspaceId(), newParentId, owner);
        fileAccess.verifyWriteAccess(newParent, owner.id());

        Path oldLocation = Path.of(entity.getLocation());
        Path newLocation = fileTree.validateWithinBasePath(Path.of(newParent.getLocation()).resolve(entity.getName()));

        if (storageAdapter.exists(newLocation.toString())) {
            throw new BusinessException(
                    "Ya existe un archivo con el nombre '" + entity.getName() + "' en ese destino");
        }

        try {
            storageAdapter.move(oldLocation.toString(), newLocation.toString());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo mover: " + oldLocation, e);
        }

        LocalDateTime now = LocalDateTime.now();
        entity.setParentId(newParent.getId());
        entity.setLocation(newLocation.toString());
        entity.setUpdatedAt(now);

        if (entity.getType() == FileType.FOLDER) {
            relocateDescendants(entity, oldLocation, newLocation, now);
        }

        fileRepository.save(entity);

        FileDTO response = fileResponses.toResponseNode(entity);
        eventPublisher.publishEvent(FileTreeChangedEvent.builder()
                .workspaceId(entity.getWorkspaceId())
                .eventType(EventType.FILE_UPDATED)
                .file(response)
                .build());
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.MOVED,
                entity.getName(), owner.id(), owner.email(), "a '" + newParent.getName() + "'");
        return response;
    }

    private void relocateDescendants(FileEntity folder, Path oldLocation, Path newLocation, LocalDateTime now) {
        // trashed nodes move on disk with their folder, so their paths must follow
        List<FileEntity> descendants = new ArrayList<>();
        fileTree.collectDescendants(folder.getId(), FileTree.groupByParentId(fileTree.allNodes(folder.getWorkspaceId())), descendants);

        for (FileEntity descendant : descendants) {
            Path relative = oldLocation.relativize(Path.of(descendant.getLocation()));
            descendant.setLocation(newLocation.resolve(relative).toString());
            descendant.setUpdatedAt(now);
        }
        fileRepository.saveAll(descendants);
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO setFavorite(Long id, boolean favorite) {
        FileEntity entity = FileAccess.requireNotTrashed(fileAccess.requireWithWriteAccess(id, userService.getMe().id()));

        entity.setFavorite(favorite);
        entity.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(entity);

        return fileResponses.toResponseNode(entity);
    }

    public ExpirySuggestion suggestExpiration(Long id) {
        FileEntity entity = FileAccess.requireNotTrashed(fileAccess.requireWithWriteAccess(id, userService.getMe().id()));
        return ExpirySuggestion.builder()
                .expiresOn(ExpiryDateFinder.find(entity.getContent()).orElse(null))
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO setExpiration(Long id, LocalDate expiresOn) {
        FileEntity entity = FileAccess.requireNotTrashed(fileAccess.requireWithWriteAccess(id, userService.getMe().id()));
        if (entity.getType() != FileType.FILE) {
            throw new BusinessException("Solo los archivos tienen vencimiento");
        }

        entity.setExpiresOn(expiresOn);
        entity.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(entity);

        return fileResponses.toResponseNode(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO setFolderCustomization(Long id, String color, String icon) {
        FileEntity entity = FileAccess.requireNotTrashed(fileAccess.requireWithWriteAccess(id, userService.getMe().id()));

        if (entity.getType() != FileType.FOLDER) {
            throw new BusinessException("Solo se puede personalizar color/ícono de una carpeta");
        }

        entity.setFolderColor(color);
        entity.setFolderIcon(icon);
        entity.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(entity);

        return fileResponses.toResponseNode(entity);
    }
}
