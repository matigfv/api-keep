package api.m2.file.event.files;

import api.m2.file.domain.shared.EventType;
import api.m2.file.dto.files.FileDTO;

public record FileTreeChangedEvent(Long workspaceId, EventType eventType, FileDTO file) {
}
