package api.m2.file.record;

import api.m2.file.enums.SharePermission;

public record SharedFolderResponse(Long id, String name, String path, SharePermission permission) {
}
