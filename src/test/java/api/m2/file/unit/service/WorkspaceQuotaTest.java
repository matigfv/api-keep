package api.m2.file.unit.service;

import api.m2.file.dto.files.UploadedFile;
import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileType;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.application.files.FileDTOMapper;
import api.m2.file.dto.files.WorkspaceUsageResponse;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import java.util.Optional;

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
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkspaceQuotaTest {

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
                .workspaceQuota(DataSize.ofBytes(20))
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
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndChecksum(anyLong(), anyString())).thenReturn(Optional.empty());
        when(fileRepository.save(any(FileEntity.class))).thenAnswer(invocation -> {
            FileEntity entity = invocation.getArgument(0);
            entity.setId(99L);
            return entity;
        });
    }

    @Test
    void uploadFile_rejectsWhenCurrentUsagePlusIncomingSizeExceedsTheQuota() {
        when(fileRepository.sumSizeByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(15L);
        var file = new MockMultipartFile("file", "grande.txt", "text/plain", "0123456789".getBytes());

        assertThatThrownBy(() -> fileService.upload().uploadFile(5L, null, UploadedFile.of(file)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cuota de almacenamiento");

        verify(fileRepository, never()).save(any(FileEntity.class));
    }

    @Test
    void uploadFile_allowsWhenCurrentUsagePlusIncomingSizeIsAtOrUnderTheQuota() {
        when(fileRepository.sumSizeByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(10L);
        var file = new MockMultipartFile("file", "justo.txt", "text/plain", "0123456789".getBytes());

        var result = fileService.upload().uploadFile(5L, null, UploadedFile.of(file));

        assertThat(result.name()).isEqualTo("Justo.txt");
    }

    @Test
    void getWorkspaceUsage_reportsUsedAndQuotaBytes() {
        when(fileRepository.sumSizeByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(12L);

        WorkspaceUsageResponse usage = fileService.browse().getWorkspaceUsage(5L);

        assertThat(usage.usedBytes()).isEqualTo(12L);
        assertThat(usage.quotaBytes()).isEqualTo(20L);
    }
}
