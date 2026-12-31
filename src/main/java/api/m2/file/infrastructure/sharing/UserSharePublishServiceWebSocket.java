package api.m2.file.infrastructure.sharing;

import api.m2.file.shared.websocket.WebSocketTopics;
import api.m2.file.shared.websocket.EventWrapper;
import api.m2.file.event.sharing.UserFileShareEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserSharePublishServiceWebSocket {

    private final SimpMessagingTemplate messagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onUserFileShareEvent(UserFileShareEvent event) {
        String topic = WebSocketTopics.userSharesNew(event.sharedWithEmail());
        log.debug("Publicando evento {} de share de usuario en {}", event.eventType(), topic);
        messagingTemplate.convertAndSend(topic, EventWrapper.builder()
                .eventType(event.eventType())
                .message(event)
                .build());
    }
}
