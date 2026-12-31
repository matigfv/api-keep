package api.keep.unit.service;

import api.keep.dto.files.UploadedFile;
import api.keep.application.files.thumbnail.ThumbnailService;
import api.keep.dto.identity.UserMe;
import api.keep.shared.config.properties.StorageProperties;
import api.keep.domain.files.FileActivity;
import api.keep.domain.files.FileEntity;
import api.keep.domain.files.FileActivityAction;
import api.keep.domain.files.FileType;
import api.keep.shared.exception.PermissionDeniedException;
import api.keep.application.files.FileActivityMapper;
import api.keep.application.files.FileDTOMapper;
import api.keep.dto.files.FileActivityResponse;
import api.keep.domain.files.FileActivityRepository;
import api.keep.domain.files.FileRepository;
import api.keep.domain.sharing.UserFileShareRepository;
import api.keep.application.files.FileActivityLogService;
import api.keep.application.identity.UserService;
import api.keep.infrastructure.files.storage.LocalFsStorageAdapter;
import api.keep.application.identity.WorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FileActivityLoggingTest {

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
                fileActivityLogService,
                mock(ThumbnailService.class));
        when(userService.getMe()).thenReturn(UserMe.builder()
                .id(1L)
                .email("user@example.com")
                .givenName("Nombre")
                .familyName("Apellido")
                .userType("PERSONAL")
                .metadata(null)
                .build());
        doNothing().when(workspaceService).verifyUserIsMemberOfWorkspace(anyLong(), anyLong());
    }

    @Test
    void uploadFile_recordsAnUploadedActivity() {
        FileEntity root = FileEntity.builder().id(2L).workspaceId(5L).name("Home").type(FileType.FOLDER)
                .location(tempDir.toString()).build();
        when(fileRepository.findByWorkspaceIdAndParentIdIsNull(5L)).thenReturn(Optional.of(root));
        when(fileRepository.save(any(FileEntity.class))).thenAnswer(invocation -> {
            FileEntity entity = invocation.getArgument(0);
            entity.setId(99L);
            return entity;
        });
        var multipartFile = new MockMultipartFile("file", "recibo.txt", "text/plain", "hola".getBytes());

        fileService.upload().uploadFile(5L, null, UploadedFile.of(multipartFile));

        verify(fileActivityLogService).record(99L, 5L, FileActivityAction.UPLOADED, "Recibo.txt", 1L, "user@example.com", null);
    }

    @Test
    void renameNode_recordsARenamedActivityWithTheOldName() {
        FileEntity file = fileAt("doc.txt");
        file.setParentId(2L);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        fileService.organization().renameNode(1L, "renombrado.txt");

        verify(fileActivityLogService).record(1L, 5L, FileActivityAction.RENAMED, "renombrado.txt",
                1L, "user@example.com", "de 'doc.txt'");
    }

    @Test
    void deleteNode_recordsADeletedActivity() {
        FileEntity file = fileAt("doc.txt");
        file.setParentId(2L);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        fileService.trash().deleteNode(1L);

        verify(fileActivityLogService).record(1L, 5L, FileActivityAction.DELETED, "doc.txt", 1L, "user@example.com", null);
    }

    @Test
    void restoreNode_recordsARestoredActivity() {
        FileEntity file = fileAt("doc.txt");
        file.setParentId(2L);
        file.setDeletedAt(java.time.LocalDateTime.now());
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        fileService.trash().restoreNode(1L);

        verify(fileActivityLogService).record(1L, 5L, FileActivityAction.RESTORED, "doc.txt", 1L, "user@example.com", null);
    }

    @Test
    void moveNode_recordsAMovedActivityNamingTheTargetFolder() {
        FileEntity file = fileAt("doc.txt");
        file.setParentId(2L);
        FileEntity newParent = FileEntity.builder().id(3L).workspaceId(5L).name("Fotos").type(FileType.FOLDER)
                .location(tempDir.resolve("Fotos").toString()).build();
        try {
            Files.createDirectory(tempDir.resolve("Fotos"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findById(3L)).thenReturn(Optional.of(newParent));

        fileService.organization().moveNode(1L, 3L);

        verify(fileActivityLogService).record(1L, 5L, FileActivityAction.MOVED, "doc.txt",
                1L, "user@example.com", "a 'Fotos'");
    }

    @Test
    void getActivity_returnsTheTimelineForAFileTheCallerCanRead() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        FileActivity activity = FileActivity.builder().id(1L).fileId(1L).workspaceId(5L)
                .action(FileActivityAction.UPLOADED).actorUserId(1L).actorEmail("user@example.com")
                .fileName("doc.txt").build();
        when(fileActivityRepository.findByFileIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(activity));
        when(fileActivityMapper.toResponse(activity)).thenReturn(
                FileActivityResponse.builder().id(1L).action(FileActivityAction.UPLOADED)
                        .actorEmail("user@example.com").fileName("doc.txt").build());

        List<FileActivityResponse> result = fileService.browse().getActivity(1L);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().action()).isEqualTo(FileActivityAction.UPLOADED);
    }

    @Test
    void getActivity_deniesAccessTheSameWayReadingTheFileWould() {
        FileEntity file = fileAt("doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        doThrow(new PermissionDeniedException("No tienes permiso para operar sobre este recurso"))
                .when(workspaceService).verifyUserIsMemberOfWorkspace(anyLong(), anyLong());

        assertThatThrownBy(() -> fileService.browse().getActivity(1L)).isInstanceOf(PermissionDeniedException.class);
    }

    private FileEntity fileAt(String filename) {
        try {
            Path path = tempDir.resolve(filename);
            Files.writeString(path, "contenido de prueba");
            return FileEntity.builder()
                    .id(1L)
                    .workspaceId(5L)
                    .name(filename)
                    .type(FileType.FILE)
                    .location(path.toString())
                    .build();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
