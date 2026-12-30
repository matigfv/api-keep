package api.m2.file.infrastructure.files;

import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.OcrStatus;
import api.m2.file.infrastructure.files.datasource.jpa.FileJpaRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JpaFileRepository implements FileRepository {

    private final FileJpaRepository repository;

    @Override
    public List<FileEntity> findByWorkspaceIdAndDeletedAtIsNull(Long workspaceId) {
        return repository.findByWorkspaceIdAndDeletedAtIsNull(workspaceId);
    }

    @Override
    public Optional<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndChecksum(Long workspaceId, String checksum) {
        return repository.findByWorkspaceIdAndDeletedAtIsNullAndChecksum(workspaceId, checksum);
    }

    @Override
    public List<FileEntity> findByWorkspaceIdAndDeletedAtIsNotNull(Long workspaceId) {
        return repository.findByWorkspaceIdAndDeletedAtIsNotNull(workspaceId);
    }

    @Override
    public List<FileEntity> findByDeletedAtBefore(LocalDateTime cutoff) {
        return repository.findByDeletedAtBefore(cutoff);
    }

    @Override
    public Optional<FileEntity> findByWorkspaceIdAndParentIdIsNull(Long workspaceId) {
        return repository.findByWorkspaceIdAndParentIdIsNull(workspaceId);
    }

    @Override
    public boolean existsByWorkspaceId(Long workspaceId) {
        return repository.existsByWorkspaceId(workspaceId);
    }

    @Override
    public long sumSizeByWorkspaceIdAndDeletedAtIsNull(Long workspaceId) {
        return repository.sumSizeByWorkspaceIdAndDeletedAtIsNull(workspaceId);
    }

    @Override
    public List<FileEntity> searchByWorkspaceIdAndQuery(Long workspaceId, String query, String terms) {
        return repository.searchByWorkspaceIdAndQuery(workspaceId, query, terms);
    }

    @Override
    public boolean existsByLocationAndDeletedAtIsNotNull(String location) {
        return repository.existsByLocationAndDeletedAtIsNotNull(location);
    }

    @Override
    public boolean existsByParentIdAndNameAndDeletedAtIsNull(Long parentId, String name) {
        return repository.existsByParentIdAndNameAndDeletedAtIsNull(parentId, name);
    }

    @Override
    public List<Long> findIdsByOcrStatus(OcrStatus status) {
        return repository.findIdsByOcrStatus(status);
    }

    @Override
    public void markUnprocessedPdfsAsPending() {
        repository.markUnprocessedPdfsAsPending();
    }

    @Override
    public void saveOcrResult(Long id, String content, OcrStatus status) {
        repository.saveOcrResult(id, content, status);
    }

    @Override
    public List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(Long workspaceId) {
        return repository.findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(workspaceId);
    }

    @Override
    public List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndExpiresOnLessThanEqualOrderByExpiresOn(Long workspaceId, LocalDate limit) {
        return repository.findByWorkspaceIdAndDeletedAtIsNullAndExpiresOnLessThanEqualOrderByExpiresOn(workspaceId, limit);
    }

    @Override
    public List<FileEntity> findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(Long workspaceId,
            int limit) {
        return repository.findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(
                workspaceId, PageRequest.of(0, limit));
    }

    @Override
    public FileEntity save(FileEntity entity) {
        return repository.save(entity);
    }

    @Override
    public List<FileEntity> saveAll(Iterable<FileEntity> entities) {
        return repository.saveAll(entities);
    }

    @Override
    public Optional<FileEntity> findById(Long id) {
        return repository.findById(id);
    }

    @Override
    public List<FileEntity> findAllById(Iterable<Long> ids) {
        return repository.findAllById(ids);
    }

    @Override
    public void delete(FileEntity entity) {
        repository.delete(entity);
    }
}
