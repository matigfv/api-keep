package api.m2.file.shared.websocket;

import lombok.Builder;
import api.m2.file.domain.shared.EventType;

@Builder
public record EventWrapper<T>(EventType eventType, T message) {
}
