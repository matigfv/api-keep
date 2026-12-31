package api.keep.shared.websocket;

import lombok.Builder;
import api.keep.domain.shared.EventType;

@Builder
public record EventWrapper<T>(EventType eventType, T message) {
}
