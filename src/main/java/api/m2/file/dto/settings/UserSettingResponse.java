package api.m2.file.dto.settings;

import api.m2.file.domain.settings.UserSettingKey;

public record UserSettingResponse(UserSettingKey key, Long value) {
}
