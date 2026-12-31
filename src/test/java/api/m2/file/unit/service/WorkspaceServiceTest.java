package api.m2.file.unit.service;

import api.m2.file.application.identity.port.IdentityClient;
import api.m2.file.dto.identity.AcceptRejectInvitationDTO;
import api.m2.file.dto.identity.WorkspaceSendInvitationDTO;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.dto.identity.WorkspaceInvitationDTO;
import api.m2.file.dto.identity.WorkspaceSentInvitationDTO;
import api.m2.file.domain.identity.InvitationStatus;
import api.m2.file.domain.settings.UserSettingKey;
import api.m2.file.domain.identity.WorkspaceRole;
import api.m2.file.shared.exception.PermissionDeniedException;
import api.m2.file.application.identity.UserService;
import api.m2.file.application.settings.UserSettingService;
import api.m2.file.application.identity.WorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceTest {

    @Mock
    IdentityClient identityClient;
    @Mock
    UserService userService;
    @Mock
    UserSettingService userSettingService;

    WorkspaceService workspaceService;

    @BeforeEach
    void setUp() {
        workspaceService = new WorkspaceService(identityClient, userService, userSettingService);
    }

    @Test
    void leaveWorkspace_delegatesToIdentityClient() {
        when(userService.getMe()).thenReturn(UserMe.builder()
                .id(1L)
                .email("a@test.com")
                .givenName("A")
                .familyName("A")
                .userType("PERSONAL")
                .metadata(null)
                .build());
        when(userSettingService.getDefaultWorkspaceId(1L)).thenReturn(Optional.of(10L));

        workspaceService.leaveWorkspace(10L);

        verify(identityClient).leaveWorkspace(10L);
        verify(userSettingService).deleteByKey(UserSettingKey.DEFAULT_WORKSPACE);
        verify(userService).evictMe();
    }

    @Test
    void leaveWorkspace_doesNotClearDefaultWhenLeavingADifferentWorkspace() {
        when(userService.getMe()).thenReturn(UserMe.builder()
                .id(1L)
                .email("a@test.com")
                .givenName("A")
                .familyName("A")
                .userType("PERSONAL")
                .metadata(null)
                .build());
        when(userSettingService.getDefaultWorkspaceId(1L)).thenReturn(Optional.of(99L));

        workspaceService.leaveWorkspace(10L);

        verify(userSettingService, never()).deleteByKey(any());
    }

    @Test
    void removeMember_delegatesToIdentityClientAndClearsTargetsDefaultIfMatching() {
        when(userSettingService.getDefaultWorkspaceId(2L)).thenReturn(Optional.of(10L));

        workspaceService.removeMember(10L, 2L);

        verify(identityClient).removeMember(10L, 2L);
        verify(userSettingService).deleteByKeyForUser(2L, UserSettingKey.DEFAULT_WORKSPACE);
    }

    @Test
    void removeMember_doesNotClearTargetsDefaultWhenItPointsElsewhere() {
        when(userSettingService.getDefaultWorkspaceId(2L)).thenReturn(Optional.of(99L));

        workspaceService.removeMember(10L, 2L);

        verify(userSettingService, never()).deleteByKeyForUser(eq(2L), any());
    }

    @Test
    void verifyUserIsMemberOfWorkspace_delegatesToIdentityClient() {
        doNothing().when(identityClient).verifyMembership(10L, 1L);

        workspaceService.verifyUserIsMemberOfWorkspace(10L, 1L);

        verify(identityClient).verifyMembership(10L, 1L);
    }

    @Test
    void verifyUserIsMemberOfWorkspace_translatesIdentityRejectionIntoPermissionDenied() {
        doThrow(new PermissionDeniedException("Forbidden"))
                .when(identityClient).verifyMembership(10L, 1L);

        assertThatThrownBy(() -> workspaceService.verifyUserIsMemberOfWorkspace(10L, 1L))
                .isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void getMyInvitations_returnsWhatIdentityClientReturns() {
        var invitation = WorkspaceInvitationDTO.builder()
                .id(1L)
                .workspaceId(10L)
                .workspaceName("Familia")
                .invitedByEmail("owner@test.com")
                .status(InvitationStatus.PENDING)
                .role(WorkspaceRole.COLLABORATOR)
                .createdAt(LocalDateTime.now())
                .build();
        when(identityClient.getInvitations()).thenReturn(List.of(invitation));

        var result = workspaceService.getMyInvitations();

        assertThat(result).containsExactly(invitation);
    }

    @Test
    void sendInvitation_delegatesToIdentityClient() {
        var body = WorkspaceSendInvitationDTO.builder()
                .workspaceId(10L)
                .emails(List.of("nuevo@test.com"))
                .role(WorkspaceRole.COLLABORATOR)
                .build();

        workspaceService.sendInvitation(10L, body);

        verify(identityClient).sendInvitation(10L, body);
    }

    @Test
    void acceptRejectInvitation_delegatesToIdentityClient() {
        var body = AcceptRejectInvitationDTO.builder()
                .id(1L)
                .status(true)
                .build();

        workspaceService.acceptRejectInvitation(body);

        verify(identityClient).acceptRejectInvitation(body);
    }

    @Test
    void getSentInvitations_returnsWhatIdentityClientReturns() {
        var invitation = WorkspaceSentInvitationDTO.builder()
                .id(1L)
                .workspaceId(10L)
                .workspaceName("Familia")
                .invitedUserEmail("invited@test.com")
                .status(InvitationStatus.PENDING)
                .role(WorkspaceRole.COLLABORATOR)
                .createdAt(LocalDateTime.now())
                .build();
        when(identityClient.getSentInvitations()).thenReturn(List.of(invitation));

        var result = workspaceService.getSentInvitations();

        assertThat(result).containsExactly(invitation);
    }

    @Test
    void cancelInvitation_delegatesToIdentityClient() {
        workspaceService.cancelInvitation(5L);

        verify(identityClient).cancelInvitation(5L);
    }
}
