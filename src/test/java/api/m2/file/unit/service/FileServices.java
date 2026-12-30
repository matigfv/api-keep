package api.m2.file.unit.service;

import api.m2.file.application.files.FileAccess;
import api.m2.file.application.files.FileActivityLogService;
import api.m2.file.application.files.FileActivityMapper;
import api.m2.file.application.files.FileBrowseService;
import api.m2.file.application.files.FileDTOMapper;
import api.m2.file.application.files.FileDownloadService;
import api.m2.file.application.files.FileOrganizationService;
import api.m2.file.application.files.FileResponses;
import api.m2.file.application.files.FileTree;
import api.m2.file.application.files.FileUploadService;
import api.m2.file.application.files.TrashService;
import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.application.identity.UserService;
import api.m2.file.application.identity.WorkspaceService;
import api.m2.file.application.sharing.ShareExpiryService;
import api.m2.file.domain.files.FileActivityRepository;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.StorageAdapter;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.shared.config.properties.StorageProperties;
import org.springframework.context.ApplicationEventPublisher;

record FileServices(FileRepository files, UserFileShareRepository shares, StorageProperties properties,
        StorageAdapter storage, FileDTOMapper mapper, UserService users, WorkspaceService workspaces,
        ApplicationEventPublisher events, FileActivityRepository activities, FileActivityMapper activityMapper,
        FileActivityLogService activityLog, ThumbnailService thumbnails) {

    private FileAccess access() {
        return new FileAccess(files, shares, workspaces);
    }

    private FileTree tree() {
        return new FileTree(files, properties, storage);
    }

    private FileResponses responses() {
        return new FileResponses(shares);
    }

    FileBrowseService browse() {
        return new FileBrowseService(files, shares, properties, mapper, users, workspaces, activities,
                activityMapper, access(), tree(), responses());
    }

    FileUploadService upload() {
        return new FileUploadService(files, properties, storage, users, workspaces, events, activityLog, tree(),
                responses());
    }

    FileDownloadService download() {
        return new FileDownloadService(files, storage, users, thumbnails, access(), tree());
    }

    FileOrganizationService organization() {
        return new FileOrganizationService(files, storage, users, events, activityLog, access(), tree(),
                responses());
    }

    TrashService trash() {
        return new TrashService(files, storage, users, workspaces, events, activityLog, thumbnails, access(),
                tree(), responses());
    }

    ShareExpiryService shareExpiry() {
        return new ShareExpiryService(files, shares, events);
    }
}
