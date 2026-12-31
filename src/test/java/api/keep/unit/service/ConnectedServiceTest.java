package api.keep.unit.service;

import api.keep.dto.files.UploadedFile;
import api.keep.application.identity.port.IdentityClient;
import api.keep.dto.identity.ApiKeyIdentity;
import api.keep.domain.connections.ConnectionShare;
import api.keep.domain.files.FileEntity;
import api.keep.domain.files.FileType;
import api.keep.domain.sharing.SharePermission;
import api.keep.shared.exception.EntityNotFoundException;
import api.keep.shared.exception.PermissionDeniedException;
import api.keep.domain.connections.ConnectionShareRepository;
import api.keep.domain.files.FileRepository;
import api.keep.application.connections.ConnectedService;
import api.keep.application.files.FileBrowseService;
import api.keep.application.files.FileDownloadService;
import api.keep.application.files.FileUploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ConnectedServiceTest {

    private static final long WORKSPACE = 3L;
    private static final long CONNECTION = 9L;
    private static final long ROOT = 1L;
    private static final long SHARED = 2L;
    private static final long CHILD = 4L;

    private final IdentityClient identityClient = mock(IdentityClient.class);
    private final ConnectionShareRepository shares = mock(ConnectionShareRepository.class);
    private final FileRepository files = mock(FileRepository.class);
    private final FileBrowseService fileBrowseService = mock(FileBrowseService.class);
    private final FileDownloadService fileDownloadService = mock(FileDownloadService.class);
    private final FileUploadService fileUploadService = mock(FileUploadService.class);
    private final ConnectedService service = new ConnectedService(identityClient, shares, files,
            fileBrowseService, fileDownloadService, fileUploadService);

    private final FileEntity child = node(CHILD, SHARED, FileType.FILE);

    @BeforeEach
    void setUp() {
        key("api-keep");
        when(files.findById(ROOT)).thenReturn(Optional.of(node(ROOT, null, FileType.FOLDER)));
        when(files.findById(SHARED)).thenReturn(Optional.of(node(SHARED, ROOT, FileType.FOLDER)));
        when(files.findById(CHILD)).thenReturn(Optional.of(child));
        share(SharePermission.READ);
    }

    @Test
    void readsWhatHangsFromASharedFolder() {
        service.download("key", CHILD);

        verify(fileDownloadService).download(child);
    }

    @Test
    void aMissingFileDoesNotRevealItsPath() {
        when(fileDownloadService.download(child)).thenThrow(new EntityNotFoundException("/srv/files/secret"));

        var error = assertThrows(EntityNotFoundException.class, () -> service.download("key", CHILD));

        assertFalse(error.getMessage().contains("/srv"));
    }

    @Test
    void hidesWhatIsAboveTheSharedFolder() {
        assertThrows(EntityNotFoundException.class, () -> service.subtree("key", ROOT));
        verifyNoInteractions(fileBrowseService, fileDownloadService, fileUploadService);
    }

    @Test
    void hidesAnotherWorkspaceAndDeletedFiles() {
        child.setWorkspaceId(WORKSPACE + 1);
        assertThrows(EntityNotFoundException.class, () -> service.download("key", CHILD));

        child.setWorkspaceId(WORKSPACE);
        child.setDeletedAt(LocalDateTime.now());
        assertThrows(EntityNotFoundException.class, () -> service.download("key", CHILD));
    }

    @Test
    void uploadsOnBehalfOfTheConnectionBelowAWritableFolder() {
        share(SharePermission.READ_WRITE);
        var sub = node(5L, SHARED, FileType.FOLDER);
        when(files.findById(5L)).thenReturn(Optional.of(sub));
        var upload = UploadedFile.of(mock(MultipartFile.class));

        service.upload("key", 5L, upload);

        verify(fileUploadService).storeUpload(sub, 7L, "Movements", upload);
    }

    @Test
    void readOnlyFolderRejectsUploads() {
        var upload = UploadedFile.of(mock(MultipartFile.class));

        assertThrows(PermissionDeniedException.class, () -> service.upload("key", SHARED, upload));
        verifyNoInteractions(fileBrowseService, fileDownloadService, fileUploadService);
    }

    @Test
    void rejectsAMissingUnknownOrForeignKey() {
        assertThrows(BadCredentialsException.class, () -> service.folders(null));

        key("api-movements");
        assertThrows(BadCredentialsException.class, () -> service.folders("key"));

        when(identityClient.introspect(any())).thenThrow(new EntityNotFoundException("no"));
        assertThrows(BadCredentialsException.class, () -> service.folders("key"));
    }

    private void key(String app) {
        when(identityClient.introspect(any()))
                .thenReturn(ApiKeyIdentity.builder()
                        .id(CONNECTION)
                        .workspaceId(WORKSPACE)
                        .app(app)
                        .name("Movements")
                        .createdBy(7L)
                        .build());
    }

    private void share(SharePermission permission) {
        when(shares.findByConnectionIdAndFileId(CONNECTION, SHARED)).thenReturn(Optional.of(
                ConnectionShare.builder().connectionId(CONNECTION).fileId(SHARED).permission(permission).build()));
    }

    private static FileEntity node(Long id, Long parentId, FileType type) {
        return FileEntity.builder().id(id).parentId(parentId).workspaceId(WORKSPACE).type(type).name("n" + id).build();
    }
}
