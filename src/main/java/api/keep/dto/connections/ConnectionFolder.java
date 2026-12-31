package api.keep.dto.connections;

import lombok.Builder;
import api.keep.domain.sharing.SharePermission;

@Builder
public record ConnectionFolder(Long folderId, String name, SharePermission permission) {
}
