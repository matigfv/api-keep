package api.m2.file.unit.service;

import api.m2.file.dto.files.UploadedFile;
import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.shared.EventType;
import api.m2.file.domain.files.FileType;
import api.m2.file.application.files.FileDTOMapper;
import api.m2.file.event.files.FileTreeChangedEvent;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.domain.files.FileActivityRepository;
import api.m2.file.application.files.FileActivityMapper;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.application.files.FileActivityLogService;
import api.m2.file.application.identity.UserService;
import api.m2.file.infrastructure.files.storage.LocalFsStorageAdapter;
import api.m2.file.application.identity.WorkspaceService;
import org.springframework.util.unit.DataSize;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileTreeEventPublishingTest {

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
    void uploadFile_publishesFileAdded() {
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

        FileTreeChangedEvent event = captureEvent();
        assertThat(event.workspaceId()).isEqualTo(5L);
        assertThat(event.eventType()).isEqualTo(EventType.FILE_ADDED);
        assertThat(event.file().name()).isEqualTo("Recibo.txt");
    }

    @Test
    void renameNode_publishesFileUpdated() {
        FileEntity file = fileAt("doc.txt");
        file.setParentId(2L);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        fileService.organization().renameNode(1L, "renombrado.txt");

        FileTreeChangedEvent event = captureEvent();
        assertThat(event.workspaceId()).isEqualTo(5L);
        assertThat(event.eventType()).isEqualTo(EventType.FILE_UPDATED);
        assertThat(event.file().name()).isEqualTo("renombrado.txt");
    }

    @Test
    void deleteNode_publishesFileDeletedWithoutFullMetadata() {
        FileEntity file = fileAt("doc.txt");
        file.setParentId(2L);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        fileService.trash().deleteNode(1L);

        FileTreeChangedEvent event = captureEvent();
        assertThat(event.workspaceId()).isEqualTo(5L);
        assertThat(event.eventType()).isEqualTo(EventType.FILE_DELETED);
        assertThat(event.file().id()).isEqualTo("1");
    }

    private FileTreeChangedEvent captureEvent() {
        ArgumentCaptor<FileTreeChangedEvent> captor = ArgumentCaptor.forClass(FileTreeChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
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
