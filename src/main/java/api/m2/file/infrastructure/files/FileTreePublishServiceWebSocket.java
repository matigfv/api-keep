package api.m2.file.infrastructure.files;

import api.m2.file.shared.websocket.WebSocketTopics;
import api.m2.file.shared.websocket.EventWrapper;
import api.m2.file.event.files.FileTreeChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileTreePublishServiceWebSocket {

    private final SimpMessagingTemplate messagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFileTreeChanged(FileTreeChangedEvent event) {
        String topic = switch (event.eventType()) {
            case FILE_ADDED -> WebSocketTopics.filesNew(event.workspaceId());
            case FILE_UPDATED -> WebSocketTopics.filesUpdate(event.workspaceId());
            case FILE_DELETED -> WebSocketTopics.filesDelete(event.workspaceId());
            case INVITATION_ADDED, MEMBERSHIP_UPDATED, WORKSPACE_LEFT, USER_FILE_SHARED, USER_FILE_SHARE_EXPIRING ->
                    throw new IllegalStateException(
                            "FileTreeChangedEvent nunca debería llevar un EventType de workspace/invitación/share de usuario: "
                                    + event.eventType());
        };
        log.debug("Publicando cambio de árbol de archivos en {}", topic);
        messagingTemplate.convertAndSend(topic, EventWrapper.builder()
                .eventType(event.eventType())
                .message(event.file())
                .build());
    }
}
