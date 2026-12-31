package api.m2.file.application.settings;

import api.m2.file.application.identity.port.IdentityClient;
import api.m2.file.dto.identity.SetDefaultWorkspaceRequest;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.domain.settings.UserSetting;
import api.m2.file.domain.settings.UserSettingKey;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.dto.settings.UserSettingResponse;
import api.m2.file.domain.settings.UserSettingRepository;
import api.m2.file.application.identity.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class UserSettingService {

    private final UserSettingRepository userSettingRepository;
    private final UserService userService;
    private final IdentityClient identityClient;

    public UserSettingResponse getByKey(UserSettingKey key) {
        UserMe me = userService.getMe();
        if (key == UserSettingKey.DEFAULT_WORKSPACE && me.metadata() != null
                && me.metadata().defaultWorkspaceId() != null) {
            return UserSettingResponse.builder()
                    .key(key)
                    .value(me.metadata().defaultWorkspaceId())
                    .build();
        }
        UserSettingResponse local = userSettingRepository.findByUserIdAndSettingKey(me.id(), key)
                .map(s -> UserSettingResponse.builder()
                        .key(s.getSettingKey())
                        .value(s.getSettingValue())
                        .build())
                .orElseThrow(() -> new EntityNotFoundException(
                        "No se encontró un default configurado para: " + key.name()));
        if (key == UserSettingKey.DEFAULT_WORKSPACE) {
            pushDefaultToIdentity(local.value());
        }
        return local;
    }

    public void pushDefaultToIdentity(Long workspaceId) {
        try {
            identityClient.setDefaultWorkspace(SetDefaultWorkspaceRequest.builder()
                    .workspaceId(workspaceId)
                    .build());
            userService.evictMe();
        } catch (RuntimeException e) {
            log.warn("No se pudo migrar el workspace default {} a api-identity: {}", workspaceId, e.getMessage());
        }
    }

    @Transactional
    public UserSettingResponse upsert(UserSettingKey key, Long value) {
        Long userId = userService.getMe().id();
        if (key == UserSettingKey.DEFAULT_WORKSPACE) {
            identityClient.setDefaultWorkspace(SetDefaultWorkspaceRequest.builder()
                    .workspaceId(value)
                    .build());
            userService.evictMe();
        }
        UserSetting setting = userSettingRepository.findByUserIdAndSettingKey(userId, key)
                .orElseGet(() -> UserSetting.builder()
                        .userId(userId)
                        .settingKey(key)
                        .build());
        setting.setSettingValue(value);
        UserSetting saved = userSettingRepository.saveAndFlush(setting);
        return UserSettingResponse.builder()
                .key(saved.getSettingKey())
                .value(saved.getSettingValue())
                .build();
    }

    @Transactional
    public void upsertForUser(Long userId, UserSettingKey key, Long value) {
        userSettingRepository.upsertSetting(userId, key.name(), value);
    }

    @Transactional
    public void deleteByKey(UserSettingKey key) {
        Long userId = userService.getMe().id();
        userSettingRepository.deleteByUserIdAndSettingKey(userId, key);
    }

    @Transactional
    public void deleteByKeyForUser(Long userId, UserSettingKey key) {
        userSettingRepository.deleteByUserIdAndSettingKey(userId, key);
    }

    public Optional<Long> getDefaultWorkspaceId(Long userId) {
        return userSettingRepository.findByUserIdAndSettingKey(userId, UserSettingKey.DEFAULT_WORKSPACE)
                .map(UserSetting::getSettingValue);
    }
}
