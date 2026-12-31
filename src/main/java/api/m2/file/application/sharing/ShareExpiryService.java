package api.m2.file.application.sharing;

import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.shared.EventType;
import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.event.sharing.UserFileShareEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShareExpiryService {

    private static final Duration EXPIRING_SHARE_REMINDER_WINDOW = Duration.ofHours(24);

    private final FileRepository fileRepository;
    private final UserFileShareRepository userFileShareRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
    @Transactional(rollbackFor = Exception.class)
    public void purgeExpiredUserShares() {
        List<UserFileShare> expired = userFileShareRepository.findByExpiresAtBefore(LocalDateTime.now());
        if (expired.isEmpty()) {
            return;
        }
        log.info("Purgando {} share(s) de usuario vencido(s)", expired.size());
        userFileShareRepository.deleteAll(expired);
    }

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
    @Transactional(rollbackFor = Exception.class)
    public void sendExpiringShareReminders() {
        LocalDateTime now = LocalDateTime.now();
        List<UserFileShare> expiringSoon = userFileShareRepository
                .findByExpiresAtBetweenAndExpiryReminderSentAtIsNull(now, now.plus(EXPIRING_SHARE_REMINDER_WINDOW));
        if (expiringSoon.isEmpty()) {
            return;
        }
        log.info("Avisando {} share(s) de usuario por vencer en las próximas 24hs", expiringSoon.size());
        List<UserFileShare> handled = new ArrayList<>();
        for (UserFileShare share : expiringSoon) {
            var file = fileRepository.findById(share.getFileId()).orElse(null);
            if (file != null && file.getDeletedAt() != null) {
                continue;
            }
            if (file != null) {
                eventPublisher.publishEvent(UserFileShareEvent.builder()
                        .shareId(share.getId())
                        .fileId(file.getId())
                        .fileName(file.getName())
                        .sharedWithEmail(share.getSharedWithEmail())
                        .sharedByEmail(null)
                        .permission(share.getPermission())
                        .expiresAt(share.getExpiresAt())
                        .eventType(EventType.USER_FILE_SHARE_EXPIRING)
                        .build());
            }
            share.setExpiryReminderSentAt(now);
            handled.add(share);
        }
        userFileShareRepository.saveAll(handled);
    }
}
