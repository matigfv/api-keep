package api.m2.file.record.connections;

import api.m2.file.enums.SharePermission;

public record ConnectionFolder(Long folderId, String name, SharePermission permission) {
}
