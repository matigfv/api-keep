package api.keep.infrastructure.settings;

import api.keep.domain.settings.UserSetting;
import api.keep.domain.settings.UserSettingKey;
import api.keep.domain.settings.UserSettingRepository;
import api.keep.infrastructure.settings.datasource.jpa.UserSettingJpaRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JpaUserSettingRepository implements UserSettingRepository {

    private final UserSettingJpaRepository repository;

    @Override
    public Optional<UserSetting> findByUserIdAndSettingKey(Long userId, UserSettingKey settingKey) {
        return repository.findByUserIdAndSettingKey(userId, settingKey);
    }

    @Override
    public void deleteByUserIdAndSettingKey(Long userId, UserSettingKey settingKey) {
        repository.deleteByUserIdAndSettingKey(userId, settingKey);
    }

    @Override
    public void upsertSetting(Long userId, String settingKey, Long settingValue) {
        repository.upsertSetting(userId, settingKey, settingValue);
    }

    @Override
    public UserSetting saveAndFlush(UserSetting entity) {
        return repository.saveAndFlush(entity);
    }
}
