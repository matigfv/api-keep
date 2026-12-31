package api.keep.unit.service;

import api.keep.dto.files.UploadedFile;
import api.keep.application.files.thumbnail.ThumbnailService;
import api.keep.dto.identity.UserMe;
import api.keep.shared.config.properties.StorageProperties;
import api.keep.domain.files.FileEntity;
import api.keep.domain.files.FileType;
import api.keep.shared.exception.BusinessException;
import api.keep.shared.exception.EntityAlreadyExistsException;
import api.keep.application.files.FileDTOMapper;
import api.keep.dto.files.FileDTO;
import api.keep.domain.sharing.UserFileShareRepository;
import api.keep.domain.files.FileActivityRepository;
import api.keep.application.files.FileActivityMapper;
import api.keep.domain.files.FileRepository;
import api.keep.application.files.FileActivityLogService;
import api.keep.application.identity.UserService;
import api.keep.infrastructure.files.storage.LocalFsStorageAdapter;
import api.keep.application.identity.WorkspaceService;
import org.springframework.util.unit.DataSize;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UploadDedupTest {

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

        FileEntity root = FileEntity.builder().id(2L).workspaceId(5L).name("Home").type(FileType.FOLDER)
                .location(tempDir.toString()).build();
        when(fileRepository.findByWorkspaceIdAndParentIdIsNull(5L)).thenReturn(Optional.of(root));
    }

    @Test
    void uploadFile_rejectsWhenIdenticalContentAlreadyExistsInWorkspace() {
        FileEntity existing = FileEntity.builder().id(10L).workspaceId(5L).name("Original.txt").type(FileType.FILE).build();
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndChecksum(anyLong(), anyString()))
                .thenReturn(Optional.of(existing));
        var multipartFile = new MockMultipartFile("file", "copia.txt", "text/plain", "mismo contenido".getBytes());

        assertThatThrownBy(() -> fileService.upload().uploadFile(5L, null, UploadedFile.of(multipartFile)))
                .isInstanceOf(EntityAlreadyExistsException.class)
                .hasMessageContaining("Original.txt");

        verify(fileRepository, never()).save(any(FileEntity.class));
        try (Stream<Path> files = Files.list(tempDir)) {
            assertThat(files).isEmpty();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void uploadFile_rejectsWhenAFileWithTheSameNameAlreadyExists() throws Exception {
        Files.writeString(tempDir.resolve("Existente.txt"), "ya estaba acá");
        var multipartFile = new MockMultipartFile("file", "existente.txt", "text/plain", "contenido nuevo".getBytes());

        assertThatThrownBy(() -> fileService.upload().uploadFile(5L, null, UploadedFile.of(multipartFile)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Existente.txt");

        verify(fileRepository, never()).save(any(FileEntity.class));
        assertThat(Files.readString(tempDir.resolve("Existente.txt"))).isEqualTo("ya estaba acá");
    }

    @Test
    void uploadFile_succeedsWhenChecksumIsUnique() {
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndChecksum(anyLong(), anyString()))
                .thenReturn(Optional.empty());
        when(fileRepository.save(any(FileEntity.class))).thenAnswer(invocation -> {
            FileEntity entity = invocation.getArgument(0);
            entity.setId(99L);
            return entity;
        });
        var multipartFile = new MockMultipartFile("file", "nuevo.txt", "text/plain", "contenido único".getBytes());

        FileDTO result = fileService.upload().uploadFile(5L, null, UploadedFile.of(multipartFile));

        assertThat(result.name()).isEqualTo("Nuevo.txt");
        verify(fileRepository).save(any(FileEntity.class));
    }

    @Test
    void uploadFile_reusesTheNameOfATrashedFileWithoutTouchingIt() throws Exception {
        var trashed = tempDir.resolve("Factura.txt");
        Files.writeString(trashed, "en la papelera");
        when(fileRepository.existsByLocationAndDeletedAtIsNotNull(trashed.toString())).thenReturn(true);
        when(fileRepository.save(any(FileEntity.class))).thenAnswer(invocation -> {
            FileEntity entity = invocation.getArgument(0);
            entity.setId(99L);
            return entity;
        });
        var multipartFile = new MockMultipartFile("file", "factura.txt", "text/plain", "nueva".getBytes());

        fileService.upload().uploadFile(5L, null, UploadedFile.of(multipartFile));

        var saved = org.mockito.ArgumentCaptor.forClass(FileEntity.class);
        verify(fileRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Factura.txt");
        assertThat(Files.readString(Path.of(saved.getValue().getLocation()))).isEqualTo("nueva");
        assertThat(Files.readString(trashed)).isEqualTo("en la papelera");
    }

    @Test
    void uploadFile_rejectsTheNameOfALiveFileStoredUnderAnotherPath() {
        when(fileRepository.existsByParentIdAndNameAndDeletedAtIsNull(2L, "Factura.txt")).thenReturn(true);
        var multipartFile = new MockMultipartFile("file", "factura.txt", "text/plain", "otra".getBytes());

        assertThatThrownBy(() -> fileService.upload().uploadFile(5L, null, UploadedFile.of(multipartFile)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Factura.txt");

        verify(fileRepository, never()).save(any(FileEntity.class));
    }

    @Test
    void uploadFile_marksPdfsPendingAndAnnouncesThem() {
        when(fileRepository.save(any(FileEntity.class))).thenAnswer(invocation -> {
            FileEntity entity = invocation.getArgument(0);
            entity.setId(99L);
            return entity;
        });
        var multipartFile = new MockMultipartFile("file", "factura.pdf", "application/pdf", "%PDF".getBytes());

        fileService.upload().uploadFile(5L, null, UploadedFile.of(multipartFile));

        var saved = org.mockito.ArgumentCaptor.forClass(FileEntity.class);
        verify(fileRepository).save(saved.capture());
        assertThat(saved.getValue().getOcrStatus()).isEqualTo(api.keep.domain.files.OcrStatus.PENDING);
        verify(eventPublisher).publishEvent(api.keep.event.files.PdfUploadedEvent.builder()
                .fileId(99L)
                .build());
    }
}
