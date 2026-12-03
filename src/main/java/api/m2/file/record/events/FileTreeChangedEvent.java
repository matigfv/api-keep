package api.m2.file.record.events;

import api.m2.file.enums.EventType;
import api.m2.file.record.FileDTO;

public record FileTreeChangedEvent(Long workspaceId, EventType eventType, FileDTO file) {
}
