package api.m2.file.dto.connections;

import api.m2.file.domain.sharing.SharePermission;

public record ConnectionFolder(Long folderId, String name, SharePermission permission) {
}
