package api.m2.file.application.files;

import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileType;
import api.m2.file.dto.files.FileDTO;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface FileDTOMapper {

    default FileDTO toFileDTO(FileEntity file, Map<Long, List<FileEntity>> childrenByParentId,
                               Map<Long, Long> sharedWithUserCountByFileId) {
        List<FileDTO> children = file.getType() == FileType.FOLDER
                ? childrenByParentId.getOrDefault(file.getId(), List.of())
                        .stream()
                        .sorted(Comparator.comparing(FileEntity::getName))
                        .map(child -> toFileDTO(child, childrenByParentId, sharedWithUserCountByFileId))
                        .toList()
                : null;

        long sharedWithUserCount = sharedWithUserCountByFileId.getOrDefault(file.getId(), 0L);

        return toFileDTO(file, children, sharedWithUserCount);
    }

    default FileDTO toFileDTO(FileEntity file, List<FileDTO> children, long sharedWithUserCount) {
        return FileDTO.builder()
                .id(file.getId().toString())
                .name(file.getName())
                .children(children)
                .metadata(FileDTO.Metadata.builder()
                        .size(file.getSize())
                        .lastModified(file.getUpdatedAt())
                        .createdAt(file.getCreatedAt())
                        .type(file.getType())
                        .contentType(file.getContentType())
                        .checksum(file.getChecksum())
                        .favorite(file.isFavorite())
                        .lastAccessedAt(file.getLastAccessedAt())
                        .folderColor(file.getFolderColor())
                        .folderIcon(file.getFolderIcon())
                        .sharedWithUserCount((int) sharedWithUserCount)
                        .expiresOn(file.getExpiresOn())
                        .build())
                .build();
    }
}
