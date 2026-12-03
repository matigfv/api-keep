package api.m2.file.service.publishing;

import api.m2.file.clients.identity.response.WorkspaceInvitationDTO;
import api.m2.file.constants.WebSocketTopics;
import api.m2.file.enums.EventType;
import api.m2.file.enums.InvitationStatus;
import api.m2.file.events.InvitationAcceptedReceivedEvent;
import api.m2.file.events.InvitationReceivedEvent;
import api.m2.file.record.events.EventWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import static api.m2.file.configuration.RabbitConfig.QUEUE_INVITATION_ACCEPTED;
import static api.m2.file.configuration.RabbitConfig.QUEUE_INVITATION_RECEIVED;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvitationPublishServiceWebSocket {

    private final SimpMessagingTemplate messagingTemplate;

    @RabbitListener(queues = QUEUE_INVITATION_RECEIVED)
    public void onInvitationReceived(InvitationReceivedEvent event) {
        log.debug("Invitación recibida desde api-identity para {}", event.invitedUserEmail());
        var invitationDTO = new WorkspaceInvitationDTO(
                event.invitationId(),
                event.workspaceId(),
                event.workspaceName(),
                event.invitedByEmail(),
                InvitationStatus.PENDING,
                event.role(),
                event.createdAt());
        String topic = WebSocketTopics.invitationsNew(event.invitedUserEmail());
        messagingTemplate.convertAndSend(topic, new EventWrapper<>(EventType.INVITATION_ADDED, invitationDTO));
    }

    @RabbitListener(queues = QUEUE_INVITATION_ACCEPTED)
    public void onInvitationAccepted(InvitationAcceptedReceivedEvent event) {
        log.debug("Invitación {} aceptada por {} en workspace {}",
                event.invitationId(), event.acceptedByEmail(), event.workspaceId());
        String topic = WebSocketTopics.workspaceMembersUpdate(event.workspaceId());
        messagingTemplate.convertAndSend(topic, new EventWrapper<>(EventType.MEMBERSHIP_UPDATED, event));
    }
}
