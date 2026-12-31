package api.m2.file.event.files;

import lombok.Builder;
import api.m2.file.domain.shared.EventType;
import api.m2.file.dto.files.FileDTO;

@Builder
public record FileTreeChangedEvent(Long workspaceId, EventType eventType, FileDTO file) {
}
