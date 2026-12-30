package api.m2.file.domain.sharing;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserFileShareRepository {

    List<UserFileShare> findByFileId(Long fileId);

    List<UserFileShare> findByFileIdIn(List<Long> fileIds);

    Optional<UserFileShare> findByFileIdAndSharedWithUserId(Long fileId, Long sharedWithUserId);

    boolean existsByFileIdAndSharedWithUserId(Long fileId, Long sharedWithUserId);

    List<UserFileShare> findActiveBySharedWithUserId(Long userId, LocalDateTime now);

    List<UserFileShare> findByExpiresAtBefore(LocalDateTime cutoff);

    List<UserFileShare> findByExpiresAtBetweenAndExpiryReminderSentAtIsNull(LocalDateTime from, LocalDateTime to);

    UserFileShare save(UserFileShare entity);

    List<UserFileShare> saveAll(Iterable<UserFileShare> entities);

    Optional<UserFileShare> findById(Long id);

    void delete(UserFileShare entity);

    void deleteAll(Iterable<? extends UserFileShare> entities);
}
