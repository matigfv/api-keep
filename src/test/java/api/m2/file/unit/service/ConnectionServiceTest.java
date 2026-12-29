package api.m2.file.unit.service;

import api.m2.file.clients.identity.IdentityClient;
import api.m2.file.clients.identity.response.ApiKeyDTO;
import api.m2.file.entity.ConnectionShare;
import api.m2.file.entity.FileEntity;
import api.m2.file.enums.FileType;
import api.m2.file.enums.SharePermission;
import api.m2.file.exceptions.BusinessException;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.record.connections.ShareWithConnectionRequest;
import api.m2.file.repository.ConnectionShareRepository;
import api.m2.file.repository.FileRepository;
import api.m2.file.service.ConnectionService;
import api.m2.file.service.UserService;
import api.m2.file.service.workspace.WorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectionServiceTest {

    private static final long WORKSPACE = 3L;
    private static final long CONNECTION = 9L;
    private static final long FOLDER = 2L;

    private final IdentityClient identityClient = mock(IdentityClient.class);
    private final ConnectionShareRepository shares = mock(ConnectionShareRepository.class);
    private final FileRepository files = mock(FileRepository.class);
    private final UserService userService = mock(UserService.class, RETURNS_DEEP_STUBS);
    private final ConnectionService service = new ConnectionService(
            identityClient, shares, files, userService, mock(WorkspaceService.class));

    private final FileEntity folder = FileEntity.builder()
            .id(FOLDER).workspaceId(WORKSPACE).type(FileType.FOLDER).name("docs").build();

    @BeforeEach
    void setUp() {
        when(identityClient.getApiKeys(WORKSPACE, "api-keep")).thenReturn(
                List.of(new ApiKeyDTO(CONNECTION, WORKSPACE, "api-keep", "Movements", "key_abc")));
        when(files.findById(FOLDER)).thenReturn(Optional.of(folder));
    }

    @Test
    void sharingAgainChangesThePermission() {
        var existing = ConnectionShare.builder().permission(SharePermission.READ).build();
        when(shares.findByConnectionIdAndFileId(CONNECTION, FOLDER)).thenReturn(Optional.of(existing));

        service.share(CONNECTION, request(SharePermission.READ_WRITE));

        var saved = ArgumentCaptor.forClass(ConnectionShare.class);
        verify(shares).save(saved.capture());
        assertEquals(SharePermission.READ_WRITE, saved.getValue().getPermission());
    }

    @Test
    void rejectsWriteOnlyForeignFoldersAndForeignConnections() {
        assertThrows(BusinessException.class, () -> service.share(CONNECTION, request(SharePermission.WRITE)));
        assertThrows(EntityNotFoundException.class,
                () -> service.share(CONNECTION + 1, request(SharePermission.READ)));
        assertThrows(EntityNotFoundException.class, () -> service.revoke(CONNECTION + 1, WORKSPACE));

        folder.setWorkspaceId(WORKSPACE + 1);
        assertThrows(EntityNotFoundException.class, () -> service.share(CONNECTION, request(SharePermission.READ)));

        verify(shares, never()).save(any());
        verify(identityClient, never()).revokeApiKey(any());
    }

    private static ShareWithConnectionRequest request(SharePermission permission) {
        return new ShareWithConnectionRequest(WORKSPACE, FOLDER, permission);
    }
}
