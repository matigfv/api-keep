package api.keep.event.files;

import lombok.Builder;
import api.keep.domain.shared.EventType;
import api.keep.dto.files.FileDTO;

@Builder
public record FileTreeChangedEvent(Long workspaceId, EventType eventType, FileDTO file) {
}
