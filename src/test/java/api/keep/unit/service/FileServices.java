package api.keep.unit.service;

import api.keep.application.files.FileAccess;
import api.keep.application.files.FileActivityLogService;
import api.keep.application.files.FileActivityMapper;
import api.keep.application.files.FileBrowseService;
import api.keep.application.files.FileDTOMapper;
import api.keep.application.files.FileDownloadService;
import api.keep.application.files.FileOrganizationService;
import api.keep.application.files.FileResponses;
import api.keep.application.files.FileTree;
import api.keep.application.files.FileUploadService;
import api.keep.application.files.TrashService;
import api.keep.application.files.thumbnail.ThumbnailService;
import api.keep.application.identity.UserService;
import api.keep.application.identity.WorkspaceService;
import api.keep.application.sharing.ShareExpiryService;
import api.keep.domain.files.FileActivityRepository;
import api.keep.domain.files.FileRepository;
import api.keep.domain.files.StorageAdapter;
import api.keep.domain.sharing.UserFileShareRepository;
import api.keep.shared.config.properties.StorageProperties;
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
