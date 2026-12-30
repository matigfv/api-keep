package api.m2.file.domain.settings;

import java.util.Optional;

public interface UserSettingRepository {

    Optional<UserSetting> findByUserIdAndSettingKey(Long userId, UserSettingKey settingKey);

    void deleteByUserIdAndSettingKey(Long userId, UserSettingKey settingKey);

    void upsertSetting(Long userId, String settingKey, Long settingValue);

    UserSetting saveAndFlush(UserSetting entity);
}
