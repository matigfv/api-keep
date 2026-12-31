package api.m2.file.unit.service;

import api.m2.file.application.identity.port.IdentityClient;
import api.m2.file.dto.identity.SetDefaultWorkspaceRequest;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.domain.settings.UserSetting;
import api.m2.file.domain.settings.UserSettingKey;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.domain.settings.UserSettingRepository;
import api.m2.file.application.identity.UserService;
import api.m2.file.application.settings.UserSettingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserSettingServiceTest {

    @Mock
    UserSettingRepository userSettingRepository;
    @Mock
    UserService userService;
    @Mock
    IdentityClient identityClient;

    UserSettingService service;

    @BeforeEach
    void setUp() {
        service = new UserSettingService(userSettingRepository, userService, identityClient);
    }

    private static UserMe meWithDefault(Long defaultWorkspaceId) {
        return UserMe.builder()
                .id(1L)
                .email("a@test.com")
                .givenName("A")
                .familyName("A")
                .userType("PERSONAL")
                .metadata(UserMe.Metadata.builder()
                        .isFirstLogin(false)
                        .hasSeenTour(true)
                        .userRole(List.of())
                        .defaultWorkspaceId(defaultWorkspaceId)
                        .build())
                .build();
    }

    private static UserSetting local(Long value) {
        return UserSetting.builder().userId(1L).settingKey(UserSettingKey.DEFAULT_WORKSPACE).settingValue(value).build();
    }

    @Test
    void getByKey_returnsIdentityDefaultWithoutTouchingLocalStorage() {
        when(userService.getMe()).thenReturn(meWithDefault(10L));

        var result = service.getByKey(UserSettingKey.DEFAULT_WORKSPACE);

        assertThat(result.value()).isEqualTo(10L);
        verify(userSettingRepository, never()).findByUserIdAndSettingKey(any(), any());
    }

    @Test
    void getByKey_pushesLocalDefaultToIdentityWhenIdentityHasNone() {
        when(userService.getMe()).thenReturn(meWithDefault(null));
        when(userSettingRepository.findByUserIdAndSettingKey(1L, UserSettingKey.DEFAULT_WORKSPACE))
                .thenReturn(Optional.of(local(7L)));

        var result = service.getByKey(UserSettingKey.DEFAULT_WORKSPACE);

        assertThat(result.value()).isEqualTo(7L);
        verify(identityClient).setDefaultWorkspace(SetDefaultWorkspaceRequest.builder()
                .workspaceId(7L)
                .build());
        verify(userService).evictMe();
    }

    @Test
    void getByKey_fallsBackToLocalDefaultWhenLazyPushFails() {
        when(userService.getMe()).thenReturn(meWithDefault(null));
        when(userSettingRepository.findByUserIdAndSettingKey(1L, UserSettingKey.DEFAULT_WORKSPACE))
                .thenReturn(Optional.of(local(7L)));
        doThrow(new RestClientResponseException("Forbidden", 403, "Forbidden", null, null, null))
                .when(identityClient).setDefaultWorkspace(any());

        var result = service.getByKey(UserSettingKey.DEFAULT_WORKSPACE);

        assertThat(result.value()).isEqualTo(7L);
        verify(userService, never()).evictMe();
    }

    @Test
    void getByKey_throwsNotFoundWhenNeitherIdentityNorLocalHaveADefault() {
        when(userService.getMe()).thenReturn(meWithDefault(null));
        when(userSettingRepository.findByUserIdAndSettingKey(1L, UserSettingKey.DEFAULT_WORKSPACE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByKey(UserSettingKey.DEFAULT_WORKSPACE))
                .isInstanceOf(EntityNotFoundException.class);
        verify(identityClient, never()).setDefaultWorkspace(any());
    }

    @Test
    void getByKey_toleratesMissingMetadata() {
        when(userService.getMe()).thenReturn(UserMe.builder()
                .id(1L)
                .email("a@test.com")
                .givenName("A")
                .familyName("A")
                .userType("PERSONAL")
                .metadata(null)
                .build());
        when(userSettingRepository.findByUserIdAndSettingKey(1L, UserSettingKey.DEFAULT_WORKSPACE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getByKey(UserSettingKey.DEFAULT_WORKSPACE))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void upsert_setsDefaultInIdentityThenEvictsCachedMeAndKeepsLocalRowInSync() {
        when(userService.getMe()).thenReturn(meWithDefault(null));
        when(userSettingRepository.findByUserIdAndSettingKey(1L, UserSettingKey.DEFAULT_WORKSPACE))
                .thenReturn(Optional.empty());
        when(userSettingRepository.saveAndFlush(any(UserSetting.class))).thenAnswer(i -> i.getArgument(0));

        var result = service.upsert(UserSettingKey.DEFAULT_WORKSPACE, 12L);

        assertThat(result.value()).isEqualTo(12L);
        InOrder order = inOrder(identityClient, userService, userSettingRepository);
        order.verify(identityClient).setDefaultWorkspace(SetDefaultWorkspaceRequest.builder()
                .workspaceId(12L)
                .build());
        order.verify(userService).evictMe();
        order.verify(userSettingRepository).saveAndFlush(any(UserSetting.class));
    }

    @Test
    void upsert_doesNotWriteLocallyWhenIdentityRejectsTheDefault() {
        when(userService.getMe()).thenReturn(meWithDefault(null));
        doThrow(new RestClientResponseException("Forbidden", 403, "Forbidden", null, null, null))
                .when(identityClient).setDefaultWorkspace(any());

        assertThatThrownBy(() -> service.upsert(UserSettingKey.DEFAULT_WORKSPACE, 12L))
                .isInstanceOf(RestClientResponseException.class);

        verify(userSettingRepository, never()).saveAndFlush(any());
        verify(userService, never()).evictMe();
    }
}
