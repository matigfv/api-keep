package api.m2.file.service.settings;

import api.m2.file.clients.identity.IdentityClient;
import api.m2.file.clients.identity.requests.SetDefaultWorkspaceRequest;
import api.m2.file.clients.identity.response.UserMe;
import api.m2.file.entity.UserSetting;
import api.m2.file.enums.UserSettingKey;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.record.settings.UserSettingResponse;
import api.m2.file.repository.UserSettingRepository;
import api.m2.file.service.UserService;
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

    // DEFAULT_WORKSPACE lives in api-identity now (read via the cached `me`). Rows still in the
    // local table are migrated lazily: pushed once when identity has none. The local code/rows go
    // away in phase 4, once the frontends no longer depend on this endpoint.
    public UserSettingResponse getByKey(UserSettingKey key) {
        UserMe me = userService.getMe();
        if (key == UserSettingKey.DEFAULT_WORKSPACE && me.metadata() != null
                && me.metadata().defaultWorkspaceId() != null) {
            return new UserSettingResponse(key, me.metadata().defaultWorkspaceId());
        }
        UserSettingResponse local = userSettingRepository.findByUserIdAndSettingKey(me.id(), key)
                .map(s -> new UserSettingResponse(s.getSettingKey(), s.getSettingValue()))
                .orElseThrow(() -> new EntityNotFoundException(
                        "No se encontró un default configurado para: " + key.name()));
        if (key == UserSettingKey.DEFAULT_WORKSPACE) {
            pushDefaultToIdentity(local.value());
        }
        return local;
    }

    /** Best-effort: sends the default to api-identity and evicts the cached `me`. A failure is
     * logged and swallowed so reads/onboarding keep working; the next read retries. */
    public void pushDefaultToIdentity(Long workspaceId) {
        try {
            identityClient.setDefaultWorkspace(new SetDefaultWorkspaceRequest(workspaceId));
            userService.evictMe();
        } catch (RuntimeException e) {
            log.warn("No se pudo migrar el workspace default {} a api-identity: {}", workspaceId, e.getMessage());
        }
    }

    @Transactional
    public UserSettingResponse upsert(UserSettingKey key, Long value) {
        Long userId = userService.getMe().id();
        if (key == UserSettingKey.DEFAULT_WORKSPACE) {
            // Identity validates membership; a rejection propagates and nothing is written locally.
            identityClient.setDefaultWorkspace(new SetDefaultWorkspaceRequest(value));
            userService.evictMe();
        }
        UserSetting setting = userSettingRepository.findByUserIdAndSettingKey(userId, key)
                .orElseGet(() -> UserSetting.builder()
                        .userId(userId)
                        .settingKey(key)
                        .build());
        setting.setSettingValue(value);
        UserSetting saved = userSettingRepository.saveAndFlush(setting);
        return new UserSettingResponse(saved.getSettingKey(), saved.getSettingValue());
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
