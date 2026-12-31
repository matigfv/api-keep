package api.m2.file.unit.service;

import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.files.FileType;
import api.m2.file.domain.sharing.SharePermission;
import api.m2.file.shared.exception.PermissionDeniedException;
import api.m2.file.application.files.FileDTOMapper;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.domain.files.FileActivityRepository;
import api.m2.file.application.files.FileActivityMapper;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.application.files.FileActivityLogService;
import api.m2.file.application.identity.UserService;
import api.m2.file.infrastructure.files.storage.LocalFsStorageAdapter;
import api.m2.file.application.identity.WorkspaceService;
import org.springframework.util.unit.DataSize;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileServiceAccessTest {


    @Mock
    FileRepository fileRepository;
    @Mock
    UserFileShareRepository userFileShareRepository;
    @Mock
    UserService userService;
    @Mock
    WorkspaceService workspaceService;
    @Mock
    FileDTOMapper fileDTOMapper;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    FileActivityRepository fileActivityRepository;
    @Mock
    FileActivityMapper fileActivityMapper;
    @Mock
    FileActivityLogService fileActivityLogService;

    @TempDir
    Path tempDir;

    FileServices fileService;

    @BeforeEach
    void setUp() {
        StorageProperties storageProperties = StorageProperties.builder()
                .basePath(tempDir.toString())
                .maxFileSize(DataSize.ofMegabytes(50))
                .workspaceQuota(DataSize.ofGigabytes(5))
                .build();
        fileService = new FileServices(
                fileRepository,
                userFileShareRepository,
                storageProperties,
                new LocalFsStorageAdapter(),
                fileDTOMapper,
                userService,
                workspaceService,
                eventPublisher,
                fileActivityRepository,
                fileActivityMapper,
                fileActivityLogService, mock(ThumbnailService.class));
        when(userService.getMe()).thenReturn(UserMe.builder()
                .id(1L)
                .email("user@example.com")
                .givenName("Nombre")
                .familyName("Apellido")
                .userType("PERSONAL")
                .metadata(null)
                .build());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void setExpiration_storesTheDateOnAFile() {
        FileEntity file = FileEntity.builder().id(6L).workspaceId(5L).type(FileType.FILE).name("dni.pdf").build();
        when(fileRepository.findById(6L)).thenReturn(Optional.of(file));

        fileService.organization().setExpiration(6L, java.time.LocalDate.of(2027, 1, 31));

        assertThat(file.getExpiresOn()).isEqualTo(java.time.LocalDate.of(2027, 1, 31));
    }

    @Test
    void setExpiration_rejectsFolders() {
        when(fileRepository.findById(2L)).thenReturn(Optional.of(folder(2L, null)));

        assertThatThrownBy(() -> fileService.organization().setExpiration(2L, java.time.LocalDate.now()))
                .isInstanceOf(api.m2.file.shared.exception.BusinessException.class);
    }

    private FileEntity folder(Long id, Long parentId) {
        return FileEntity.builder().id(id).parentId(parentId).workspaceId(5L).name("f" + id)
                .type(FileType.FOLDER).location(tempDir.toString()).build();
    }

    @Test
    void downloadFile_allowsNativeWorkspaceMembers() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        doNothing().when(workspaceService).verifyUserIsMemberOfWorkspace(5L, 1L);

        var result = fileService.download().downloadFile(1L);

        assertThat(result.filename()).isEqualTo("doc.txt");
    }

    @Test
    void downloadFile_deniesNonMembersWithoutAnyShare() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        denyNativeMembership();

        assertThatThrownBy(() -> fileService.download().downloadFile(1L))
                .isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void deleteNode_deniesWriteWhenTheUserShareOnlyGrantsRead() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L))
                .thenReturn(Optional.of(userShareWith(1L, SharePermission.READ, null)));

        assertThatThrownBy(() -> fileService.trash().deleteNode(1L))
                .isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void downloadFile_allowsReadWhenSharedDirectlyWithTheUser() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L))
                .thenReturn(Optional.of(userShareWith(1L, SharePermission.READ, null)));

        var result = fileService.download().downloadFile(1L);

        assertThat(result.filename()).isEqualTo("doc.txt");
    }

    @Test
    void downloadFile_deniesReadWhenTheUserShareOnlyGrantsWrite() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L))
                .thenReturn(Optional.of(userShareWith(1L, SharePermission.WRITE, null)));

        assertThatThrownBy(() -> fileService.download().downloadFile(1L))
                .isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void downloadFile_deniesReadWhenTheUserShareHasAlreadyExpired() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L))
                .thenReturn(Optional.of(userShareWith(1L, SharePermission.READ, LocalDateTime.now().minusDays(1))));

        assertThatThrownBy(() -> fileService.download().downloadFile(1L))
                .isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void downloadFile_allowsReadWhenTheUserShareExpiresInTheFuture() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L))
                .thenReturn(Optional.of(userShareWith(1L, SharePermission.READ, LocalDateTime.now().plusDays(1))));

        var result = fileService.download().downloadFile(1L);

        assertThat(result.filename()).isEqualTo("doc.txt");
    }

    @Test
    void downloadFile_cascadesAccessFromASharedAncestorFolderToAFileInsideIt() {
        FileEntity file = fileAt("doc.txt");
        FileEntity parentFolder = FileEntity.builder()
                .id(2L).workspaceId(5L).parentId(null).name("Carpeta").type(FileType.FOLDER).build();
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findById(2L)).thenReturn(Optional.of(parentFolder));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L)).thenReturn(Optional.empty());
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(2L, 1L))
                .thenReturn(Optional.of(userShareWith(2L, SharePermission.READ, null)));

        var result = fileService.download().downloadFile(1L);

        assertThat(result.filename()).isEqualTo("doc.txt");
    }

    @Test
    void downloadFile_deniesAccessWhenNeitherTheFileNorAnyAncestorFolderIsShared() {
        FileEntity file = fileAt("doc.txt");
        FileEntity parentFolder = FileEntity.builder()
                .id(2L).workspaceId(5L).parentId(null).name("Carpeta").type(FileType.FOLDER).build();
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findById(2L)).thenReturn(Optional.of(parentFolder));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L)).thenReturn(Optional.empty());
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(2L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileService.download().downloadFile(1L))
                .isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void moveNode_deniesMovingToAFolderTheUserHasNoAccessTo() {
        FileEntity file = fileAt("doc.txt");
        FileEntity destinationFolder = FileEntity.builder()
                .id(3L).workspaceId(5L).parentId(null).name("Otra carpeta").type(FileType.FOLDER)
                .location(tempDir.resolve("otra-carpeta").toString()).build();
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findById(3L)).thenReturn(Optional.of(destinationFolder));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(java.util.List.of(file, destinationFolder));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L))
                .thenReturn(Optional.of(userShareWith(1L, SharePermission.WRITE, null)));
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(3L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileService.organization().moveNode(1L, 3L))
                .isInstanceOf(PermissionDeniedException.class);
    }

    @Test
    void moveNode_allowsMovingToAFolderTheUserHasWriteAccessTo() throws IOException {
        FileEntity file = fileAt("doc.txt");
        Path destinationPath = tempDir.resolve("otra-carpeta");
        Files.createDirectory(destinationPath);
        FileEntity destinationFolder = FileEntity.builder()
                .id(3L).workspaceId(5L).parentId(null).name("Otra carpeta").type(FileType.FOLDER)
                .location(destinationPath.toString()).build();
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findById(3L)).thenReturn(Optional.of(destinationFolder));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(java.util.List.of(file, destinationFolder));
        denyNativeMembership();
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(1L, 1L))
                .thenReturn(Optional.of(userShareWith(1L, SharePermission.WRITE, null)));
        when(userFileShareRepository.findByFileIdAndSharedWithUserId(3L, 1L))
                .thenReturn(Optional.of(userShareWith(3L, SharePermission.WRITE, null)));

        var result = fileService.organization().moveNode(1L, 3L);

        assertThat(result.name()).isEqualTo("doc.txt");
    }

    private UserFileShare userShareWith(Long fileId, SharePermission permission, LocalDateTime expiresAt) {
        return UserFileShare.builder()
                .id(9L).fileId(fileId).sharedWithUserId(1L).sharedWithEmail("user@example.com")
                .permission(permission).expiresAt(expiresAt).createdBy(2L).build();
    }

    private FileEntity fileAt(String filename) {
        try {
            Path path = tempDir.resolve(filename);
            Files.writeString(path, "contenido de prueba");
            return FileEntity.builder()
                    .id(1L)
                    .workspaceId(5L)
                    .parentId(2L)
                    .name(filename)
                    .type(FileType.FILE)
                    .location(path.toString())
                    .build();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void denyNativeMembership() {
        doThrow(new PermissionDeniedException("No tienes permiso para operar sobre este recurso"))
                .when(workspaceService).verifyUserIsMemberOfWorkspace(anyLong(), anyLong());
    }

    private static void authenticateAsClient(String app) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("app", app)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
