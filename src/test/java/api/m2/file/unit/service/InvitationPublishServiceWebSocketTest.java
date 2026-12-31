package api.m2.file.unit.service;

import api.m2.file.dto.identity.WorkspaceInvitationDTO;
import api.m2.file.domain.shared.EventType;
import api.m2.file.domain.identity.InvitationStatus;
import api.m2.file.domain.identity.WorkspaceRole;
import api.m2.file.event.identity.InvitationAcceptedReceivedEvent;
import api.m2.file.event.identity.InvitationReceivedEvent;
import api.m2.file.shared.websocket.EventWrapper;
import api.m2.file.infrastructure.identity.InvitationPublishServiceWebSocket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class InvitationPublishServiceWebSocketTest {

    @Mock
    SimpMessagingTemplate messagingTemplate;

    InvitationPublishServiceWebSocket service;

    @BeforeEach
    void setUp() {
        service = new InvitationPublishServiceWebSocket(messagingTemplate);
    }

    @Test
    void onInvitationReceived_publishesToTheInvitedUsersEmailScopedTopicAsAWorkspaceInvitationDTO() {
        var createdAt = LocalDateTime.now();
        var event = InvitationReceivedEvent.builder()
                .invitationId(1L)
                .workspaceId(10L)
                .workspaceName("Casa")
                .invitedByEmail("owner@example.com")
                .invitedUserEmail("invited@example.com")
                .role(WorkspaceRole.COLLABORATOR)
                .createdAt(createdAt)
                .build();

        service.onInvitationReceived(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<EventWrapper<WorkspaceInvitationDTO>> captor = ArgumentCaptor.forClass(EventWrapper.class);
        verify(messagingTemplate).convertAndSend(
                org.mockito.ArgumentMatchers.eq("/topic/invitations/invited@example.com/new"),
                captor.capture());

        var wrapper = captor.getValue();
        assertThat(wrapper.eventType()).isEqualTo(EventType.INVITATION_ADDED);
        var dto = wrapper.message();
        assertThat(dto.id()).isEqualTo(1L);
        assertThat(dto.workspaceId()).isEqualTo(10L);
        assertThat(dto.workspaceName()).isEqualTo("Casa");
        assertThat(dto.invitedByEmail()).isEqualTo("owner@example.com");
        assertThat(dto.status()).isEqualTo(InvitationStatus.PENDING);
        assertThat(dto.role()).isEqualTo(WorkspaceRole.COLLABORATOR);
        assertThat(dto.createdAt()).isEqualTo(createdAt);
    }

    @Test
    void onInvitationAccepted_publishesToTheWorkspacesMembersTopic() {
        var event = InvitationAcceptedReceivedEvent.builder()
                .invitationId(1L)
                .workspaceId(10L)
                .workspaceName("Casa")
                .acceptedByEmail("invited@example.com")
                .acceptedAt(LocalDateTime.now())
                .build();

        service.onInvitationAccepted(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<EventWrapper<InvitationAcceptedReceivedEvent>> captor = ArgumentCaptor.forClass(EventWrapper.class);
        verify(messagingTemplate).convertAndSend(
                org.mockito.ArgumentMatchers.eq("/topic/workspace/10/members/update"),
                captor.capture());

        var wrapper = captor.getValue();
        assertThat(wrapper.eventType()).isEqualTo(EventType.MEMBERSHIP_UPDATED);
        assertThat(wrapper.message()).isEqualTo(event);
    }
}
