package api.keep.dto.settings;

import lombok.Builder;
import api.keep.domain.settings.UserSettingKey;

@Builder
public record UserSettingResponse(UserSettingKey key, Long value) {
}
