package api.m2.file.infrastructure.sharing;

import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.infrastructure.sharing.datasource.jpa.UserFileShareJpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JpaUserFileShareRepository implements UserFileShareRepository {

    private final UserFileShareJpaRepository repository;

    @Override
    public List<UserFileShare> findByFileId(Long fileId) {
        return repository.findByFileId(fileId);
    }

    @Override
    public List<UserFileShare> findByFileIdIn(List<Long> fileIds) {
        return repository.findByFileIdIn(fileIds);
    }

    @Override
    public Optional<UserFileShare> findByFileIdAndSharedWithUserId(Long fileId, Long sharedWithUserId) {
        return repository.findByFileIdAndSharedWithUserId(fileId, sharedWithUserId);
    }

    @Override
    public boolean existsByFileIdAndSharedWithUserId(Long fileId, Long sharedWithUserId) {
        return repository.existsByFileIdAndSharedWithUserId(fileId, sharedWithUserId);
    }

    @Override
    public List<UserFileShare> findActiveBySharedWithUserId(Long userId, LocalDateTime now) {
        return repository.findActiveBySharedWithUserId(userId, now);
    }

    @Override
    public List<UserFileShare> findByExpiresAtBefore(LocalDateTime cutoff) {
        return repository.findByExpiresAtBefore(cutoff);
    }

    @Override
    public List<UserFileShare> findByExpiresAtBetweenAndExpiryReminderSentAtIsNull(LocalDateTime from, LocalDateTime to) {
        return repository.findByExpiresAtBetweenAndExpiryReminderSentAtIsNull(from, to);
    }

    @Override
    public UserFileShare save(UserFileShare entity) {
        return repository.save(entity);
    }

    @Override
    public List<UserFileShare> saveAll(Iterable<UserFileShare> entities) {
        return repository.saveAll(entities);
    }

    @Override
    public Optional<UserFileShare> findById(Long id) {
        return repository.findById(id);
    }

    @Override
    public void delete(UserFileShare entity) {
        repository.delete(entity);
    }

    @Override
    public void deleteAll(Iterable<? extends UserFileShare> entities) {
        repository.deleteAll(entities);
    }
}
