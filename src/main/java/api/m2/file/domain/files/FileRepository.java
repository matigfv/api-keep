package api.m2.file.domain.files;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface FileRepository {

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNull(Long workspaceId);

    Optional<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndChecksum(Long workspaceId, String checksum);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNotNull(Long workspaceId);

    List<FileEntity> findByDeletedAtBefore(LocalDateTime cutoff);

    Optional<FileEntity> findByWorkspaceIdAndParentIdIsNull(Long workspaceId);

    boolean existsByWorkspaceId(Long workspaceId);

    long sumSizeByWorkspaceIdAndDeletedAtIsNull(Long workspaceId);

    List<FileEntity> searchByWorkspaceIdAndQuery(Long workspaceId, String query, String terms);

    boolean existsByLocationAndDeletedAtIsNotNull(String location);

    boolean existsByParentIdAndNameAndDeletedAtIsNull(Long parentId, String name);

    List<Long> findIdsByOcrStatus(OcrStatus status);

    void markUnprocessedPdfsAsPending();

    void saveOcrResult(Long id, String content, OcrStatus status);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(Long workspaceId);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndExpiresOnLessThanEqualOrderByExpiresOn(Long workspaceId, LocalDate limit);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(Long workspaceId, Pageable pageable);

    FileEntity save(FileEntity entity);

    List<FileEntity> saveAll(Iterable<FileEntity> entities);

    Optional<FileEntity> findById(Long id);

    List<FileEntity> findAllById(Iterable<Long> ids);

    void delete(FileEntity entity);
}
