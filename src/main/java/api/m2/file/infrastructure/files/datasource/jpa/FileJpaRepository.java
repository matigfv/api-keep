package api.m2.file.infrastructure.files.datasource.jpa;

import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.OcrStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface FileJpaRepository extends JpaRepository<FileEntity, Long> {
    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNull(Long workspaceId);

    Optional<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndChecksum(Long workspaceId, String checksum);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNotNull(Long workspaceId);

    List<FileEntity> findByDeletedAtBefore(LocalDateTime cutoff);

    Optional<FileEntity> findByWorkspaceIdAndParentIdIsNull(Long workspaceId);

    boolean existsByWorkspaceId(Long workspaceId);

    @Query("select coalesce(sum(f.size), 0) from FileEntity f "
            + "where f.workspaceId = :workspaceId and f.deletedAt is null and f.type = api.m2.file.domain.files.FileType.FILE")
    long sumSizeByWorkspaceIdAndDeletedAtIsNull(@Param("workspaceId") Long workspaceId);

    @Query(nativeQuery = true, value = "select f.* from files f "
            + "where f.workspace_id = :workspaceId and f.deleted_at is null "
            + "and (lower(f.name) like lower(concat('%', :query, '%')) "
            + "or (:terms <> '' and match(f.content) against (:terms in boolean mode)) "
            + "or (:terms = '' and lower(f.content) like lower(concat('%', :query, '%')))) "
            + "order by f.name")
    List<FileEntity> searchByWorkspaceIdAndQuery(@Param("workspaceId") Long workspaceId, @Param("query") String query,
            @Param("terms") String terms);

    boolean existsByLocationAndDeletedAtIsNotNull(String location);

    boolean existsByParentIdAndNameAndDeletedAtIsNull(Long parentId, String name);

    @Query("select f.id from FileEntity f where f.ocrStatus = :status order by f.id")
    List<Long> findIdsByOcrStatus(@Param("status") OcrStatus status);

    @Modifying
    @Transactional
    @Query("update FileEntity f set f.ocrStatus = api.m2.file.domain.files.OcrStatus.PENDING "
            + "where f.type = api.m2.file.domain.files.FileType.FILE and f.deletedAt is null "
            + "and (lower(f.name) like '%.pdf' or lower(f.name) like '%.jpg' "
            + "or lower(f.name) like '%.jpeg' or lower(f.name) like '%.png') "
            + "and (f.ocrStatus is null or f.ocrStatus = api.m2.file.domain.files.OcrStatus.FAILED)")
    void markUnprocessedPdfsAsPending();

    @Modifying
    @Transactional
    @Query("update FileEntity f set f.content = :content, f.ocrStatus = :status where f.id = :id")
    void saveOcrResult(@Param("id") Long id, @Param("content") String content, @Param("status") OcrStatus status);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(Long workspaceId);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndExpiresOnLessThanEqualOrderByExpiresOn(
            Long workspaceId, LocalDate limit);

    List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(
            Long workspaceId, Pageable pageable);
}
