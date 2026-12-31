package api.m2.file.dto.settings;

import lombok.Builder;
import api.m2.file.domain.settings.UserSettingKey;

@Builder
public record UserSettingResponse(UserSettingKey key, Long value) {
}
