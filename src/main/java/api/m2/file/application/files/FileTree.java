package api.m2.file.application.files;

import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.FileType;
import api.m2.file.domain.files.StorageAdapter;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.shared.exception.PermissionDeniedException;
import api.m2.file.shared.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class FileTree {

    private static final String ROOT_PATH = "Home";

    private final FileRepository fileRepository;
    private final StorageProperties storageProperties;
    private final StorageAdapter storageAdapter;

    public FileEntity getOrCreateRoot(Long workspaceId, UserMe owner) {
        return fileRepository.findByWorkspaceIdAndParentIdIsNull(workspaceId)
                .orElseGet(() -> {
                    LocalDateTime now = LocalDateTime.now();
                    FileEntity root = FileEntity.builder()
                            .ownerId(owner.id())
                            .workspaceId(workspaceId)
                            .name(ROOT_PATH)
                            .type(FileType.FOLDER)
                            .location("%s/%s".formatted(storageProperties.basePath(), workspaceId))
                            .createdAt(now)
                            .updatedAt(now)
                            .build();
                    return fileRepository.save(root);
                });
    }

    public FileEntity resolveParent(Long workspaceId, Long parentId, UserMe owner) {
        if (parentId == null) {
            return getOrCreateRoot(workspaceId, owner);
        }

        FileEntity parent = fileRepository.findById(parentId)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró la carpeta con id " + parentId));

        FileAccess.requireNotTrashed(parent);

        if (parent.getType() != FileType.FOLDER) {
            throw new BusinessException("El destino no es una carpeta");
        }

        if (!parent.getWorkspaceId().equals(workspaceId)) {
            throw new PermissionDeniedException("No tiene permisos sobre esta carpeta");
        }

        return parent;
    }

    public void verifyNameIsFree(Long parentId, String filename) {
        if (fileRepository.existsByParentIdAndNameAndDeletedAtIsNull(parentId, filename)) {
            throw new BusinessException("Ya existe un archivo con el nombre '" + filename + "' en ese destino");
        }
    }

    public Map<Long, List<FileEntity>> childrenByParentId(Long workspaceId) {
        return fileRepository.findByWorkspaceIdAndDeletedAtIsNull(workspaceId).stream()
                .filter(f -> f.getParentId() != null)
                .collect(Collectors.groupingBy(FileEntity::getParentId));
    }

    public List<FileEntity> allNodes(Long workspaceId) {
        List<FileEntity> all = new ArrayList<>(fileRepository.findByWorkspaceIdAndDeletedAtIsNull(workspaceId));
        all.addAll(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(workspaceId));
        return all;
    }

    public static Map<Long, List<FileEntity>> groupByParentId(List<FileEntity> files) {
        return files.stream()
                .filter(f -> f.getParentId() != null)
                .collect(Collectors.groupingBy(FileEntity::getParentId));
    }

    public List<FileEntity> collectSubtree(FileEntity root, List<FileEntity> pool) {
        Map<Long, List<FileEntity>> childrenByParentId = groupByParentId(pool);
        List<FileEntity> subtree = new ArrayList<>();
        subtree.add(root);
        collectDescendants(root.getId(), childrenByParentId, subtree);
        return subtree;
    }

    public void collectDescendants(Long parentId, Map<Long, List<FileEntity>> childrenByParentId, List<FileEntity> acc) {
        for (FileEntity child : childrenByParentId.getOrDefault(parentId, List.of())) {
            acc.add(child);
            collectDescendants(child.getId(), childrenByParentId, acc);
        }
    }

    public boolean isDescendant(Long ancestorId, Long candidateId, Map<Long, List<FileEntity>> childrenByParentId) {
        for (FileEntity child : childrenByParentId.getOrDefault(ancestorId, List.of())) {
            if (child.getId().equals(candidateId) || isDescendant(child.getId(), candidateId, childrenByParentId)) {
                return true;
            }
        }
        return false;
    }

    public Path validateWithinBasePath(Path path) {
        Path basePath = Path.of(storageProperties.basePath()).normalize().toAbsolutePath();
        Path normalized = path.normalize().toAbsolutePath();

        if (!normalized.startsWith(basePath)) {
            throw new ServiceException("La ubicación está fuera del directorio permitido");
        }

        return normalized;
    }

    public String resolveContentType(Path location) {
        try {
            String contentType = storageAdapter.probeContentType(location.toString());
            return contentType != null ? contentType : "application/octet-stream";
        } catch (IOException e) {
            return "application/octet-stream";
        }
    }
}
