package api.m2.file.dto.connections;

import lombok.Builder;
import api.m2.file.domain.sharing.SharePermission;

@Builder
public record ConnectionFolder(Long folderId, String name, SharePermission permission) {
}
