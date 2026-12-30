package api.m2.file.application.files;

import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.dto.files.FileDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class FileResponses {

    private final UserFileShareRepository userFileShareRepository;

    private int activeUserShareCount(Long fileId) {
        LocalDateTime now = LocalDateTime.now();
        return (int) userFileShareRepository.findByFileId(fileId).stream()
                .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(now))
                .count();
    }

    public FileDTO toResponseNode(FileEntity entity) {
        return toResponseNode(entity, activeUserShareCount(entity.getId()));
    }

    public FileDTO toResponseNode(FileEntity entity, int sharedWithUserCount) {
        return FileDTO.builder()
                .id(entity.getId().toString())
                .name(entity.getName())
                .metadata(FileDTO.Metadata.builder()
                        .type(entity.getType())
                        .size(entity.getSize())
                        .lastModified(entity.getUpdatedAt())
                        .createdAt(entity.getCreatedAt())
                        .contentType(entity.getContentType())
                        .checksum(entity.getChecksum())
                        .favorite(entity.isFavorite())
                        .lastAccessedAt(entity.getLastAccessedAt())
                        .folderColor(entity.getFolderColor())
                        .folderIcon(entity.getFolderIcon())
                        .expiresOn(entity.getExpiresOn())
                        .sharedWithUserCount(sharedWithUserCount)
                        .build())
                .build();
    }

    public List<FileDTO> toResponseNodes(List<FileEntity> entities) {
        List<Long> fileIds = entities.stream().map(FileEntity::getId).toList();
        LocalDateTime activeCutoff = LocalDateTime.now();
        Map<Long, Long> sharedWithUserCountByFileId = userFileShareRepository.findByFileIdIn(fileIds).stream()
                .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(activeCutoff))
                .collect(Collectors.groupingBy(UserFileShare::getFileId, Collectors.counting()));

        return entities.stream()
                .map(entity -> toResponseNode(entity,
                        sharedWithUserCountByFileId.getOrDefault(entity.getId(), 0L).intValue()))
                .toList();
    }
}
