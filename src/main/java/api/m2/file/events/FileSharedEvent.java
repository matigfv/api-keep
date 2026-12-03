package api.m2.file.events;

import api.m2.file.enums.SharePermission;

public record FileSharedEvent(
        Long fileId,
        String fileName,
        String apiName,
        SharePermission permission,
        Long sharedByUserId) {
}
