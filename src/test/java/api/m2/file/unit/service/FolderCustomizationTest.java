package api.m2.file.unit.service;

import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileType;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.application.files.FileDTOMapper;
import api.m2.file.dto.files.FileDTO;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.domain.files.FileActivityRepository;
import api.m2.file.application.files.FileActivityMapper;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.application.files.FileActivityLogService;
import api.m2.file.application.identity.UserService;
import api.m2.file.infrastructure.files.storage.LocalFsStorageAdapter;
import api.m2.file.application.identity.WorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FolderCustomizationTest {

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
    void setFolderCustomization_setsColorAndIconOnAFolder() {
        FileEntity folder = folderAt(1L, "Viajes");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));

        FileDTO result = fileService.organization().setFolderCustomization(1L, "#4a6fa5", "rocket");

        assertThat(folder.getFolderColor()).isEqualTo("#4a6fa5");
        assertThat(folder.getFolderIcon()).isEqualTo("rocket");
        assertThat(result.metadata().folderColor()).isEqualTo("#4a6fa5");
        assertThat(result.metadata().folderIcon()).isEqualTo("rocket");
        verify(fileRepository).save(folder);
    }

    @Test
    void setFolderCustomization_clearsColorAndIconWhenNullPassed() {
        FileEntity folder = folderAt(1L, "Viajes");
        folder.setFolderColor("#4a6fa5");
        folder.setFolderIcon("rocket");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));

        FileDTO result = fileService.organization().setFolderCustomization(1L, null, null);

        assertThat(folder.getFolderColor()).isNull();
        assertThat(folder.getFolderIcon()).isNull();
        assertThat(result.metadata().folderColor()).isNull();
        assertThat(result.metadata().folderIcon()).isNull();
    }

    @Test
    void setFolderCustomization_throwsWhenTheNodeDoesNotExist() {
        when(fileRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileService.organization().setFolderCustomization(99L, "#4a6fa5", "rocket"))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void setFolderCustomization_throwsWhenTheNodeIsNotAFolder() {
        FileEntity file = FileEntity.builder()
                .id(1L)
                .workspaceId(5L)
                .parentId(2L)
                .name("doc.txt")
                .type(FileType.FILE)
                .build();
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        assertThatThrownBy(() -> fileService.organization().setFolderCustomization(1L, "#4a6fa5", "rocket"))
                .isInstanceOf(BusinessException.class);
    }

    private FileEntity folderAt(Long id, String name) {
        return FileEntity.builder()
                .id(id)
                .workspaceId(5L)
                .parentId(2L)
                .name(name)
                .type(FileType.FOLDER)
                .build();
    }
}
