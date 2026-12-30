package api.m2.file.infrastructure.sharing.datasource.jpa;

import api.m2.file.domain.sharing.UserFileShare;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserFileShareJpaRepository extends JpaRepository<UserFileShare, Long> {
    List<UserFileShare> findByFileId(Long fileId);

    List<UserFileShare> findByFileIdIn(List<Long> fileIds);

    Optional<UserFileShare> findByFileIdAndSharedWithUserId(Long fileId, Long sharedWithUserId);

    boolean existsByFileIdAndSharedWithUserId(Long fileId, Long sharedWithUserId);

    @Query("SELECT s FROM UserFileShare s WHERE s.sharedWithUserId = :userId "
            + "AND (s.expiresAt IS NULL OR s.expiresAt > :now)")
    List<UserFileShare> findActiveBySharedWithUserId(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    List<UserFileShare> findByExpiresAtBefore(LocalDateTime cutoff);

    List<UserFileShare> findByExpiresAtBetweenAndExpiryReminderSentAtIsNull(LocalDateTime from, LocalDateTime to);
}
