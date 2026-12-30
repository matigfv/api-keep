package api.m2.file.shared.websocket;

import api.m2.file.domain.shared.EventType;

public record EventWrapper<T>(EventType eventType, T message) {
}
