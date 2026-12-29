package api.m2.file.unit.service;

import api.m2.file.clients.identity.IdentityClient;
import api.m2.file.clients.identity.response.ApiKeyIdentity;
import api.m2.file.entity.ConnectionShare;
import api.m2.file.entity.FileEntity;
import api.m2.file.enums.FileType;
import api.m2.file.enums.SharePermission;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.exceptions.PermissionDeniedException;
import api.m2.file.repository.ConnectionShareRepository;
import api.m2.file.repository.FileRepository;
import api.m2.file.service.ConnectedService;
import api.m2.file.service.FileService;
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
    private final FileService fileService = mock(FileService.class);
    private final ConnectedService service = new ConnectedService(identityClient, shares, files, fileService);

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

        verify(fileService).download(child);
    }

    @Test
    void aMissingFileDoesNotRevealItsPath() {
        when(fileService.download(child)).thenThrow(new EntityNotFoundException("/srv/files/secret"));

        var error = assertThrows(EntityNotFoundException.class, () -> service.download("key", CHILD));

        assertFalse(error.getMessage().contains("/srv"));
    }

    @Test
    void hidesWhatIsAboveTheSharedFolder() {
        assertThrows(EntityNotFoundException.class, () -> service.subtree("key", ROOT));
        verifyNoInteractions(fileService);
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
        var upload = mock(MultipartFile.class);

        service.upload("key", 5L, upload);

        verify(fileService).storeUpload(sub, 7L, "Movements", upload);
    }

    @Test
    void readOnlyFolderRejectsUploads() {
        var upload = mock(MultipartFile.class);

        assertThrows(PermissionDeniedException.class, () -> service.upload("key", SHARED, upload));
        verifyNoInteractions(fileService);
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
                .thenReturn(new ApiKeyIdentity(CONNECTION, WORKSPACE, app, "Movements", 7L));
    }

    private void share(SharePermission permission) {
        when(shares.findByConnectionIdAndFileId(CONNECTION, SHARED)).thenReturn(Optional.of(
                ConnectionShare.builder().connectionId(CONNECTION).fileId(SHARED).permission(permission).build()));
    }

    private static FileEntity node(Long id, Long parentId, FileType type) {
        return FileEntity.builder().id(id).parentId(parentId).workspaceId(WORKSPACE).type(type).name("n" + id).build();
    }
}
