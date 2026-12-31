package api.keep.unit.service;

import api.keep.application.files.thumbnail.ThumbnailService;
import api.keep.dto.identity.UserMe;
import api.keep.shared.config.properties.StorageProperties;
import api.keep.domain.files.FileEntity;
import api.keep.domain.sharing.UserFileShare;
import api.keep.domain.files.FileType;
import api.keep.domain.sharing.SharePermission;
import api.keep.shared.exception.EntityNotFoundException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.util.unit.DataSize;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FavoritesAndRecentTest {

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
    void setFavorite_marksAFileAsFavorite() {
        FileEntity file = fileAt(1L, "doc.txt");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        FileDTO result = fileService.organization().setFavorite(1L, true);

        assertThat(file.isFavorite()).isTrue();
        assertThat(result.metadata().favorite()).isTrue();
        verify(fileRepository).save(file);
    }

    @Test
    void setFavorite_unmarksAFavoriteFile() {
        FileEntity file = fileAt(1L, "doc.txt");
        file.setFavorite(true);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        FileDTO result = fileService.organization().setFavorite(1L, false);

        assertThat(file.isFavorite()).isFalse();
        assertThat(result.metadata().favorite()).isFalse();
    }

    @Test
    void setFavorite_throwsWhenTheNodeDoesNotExist() {
        when(fileRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileService.organization().setFavorite(99L, true)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void listFavorites_returnsOnlyFavoritedFiles() {
        FileEntity favorite = fileAt(1L, "importante.txt");
        favorite.setFavorite(true);
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(5L)).thenReturn(List.of(favorite));

        List<FileDTO> result = fileService.browse().listFavorites(5L);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo("1");
        assertThat(result.getFirst().metadata().favorite()).isTrue();
        verify(workspaceService).verifyUserIsMemberOfWorkspace(5L, 1L);
    }

    @Test
    void listFavorites_batchesTheShareCountLookupInsteadOfOneQueryPerFile() {
        FileEntity first = fileAt(1L, "a.txt");
        first.setFavorite(true);
        FileEntity second = fileAt(2L, "b.txt");
        second.setFavorite(true);
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(5L)).thenReturn(List.of(first, second));
        when(userFileShareRepository.findByFileIdIn(List.of(1L, 2L))).thenReturn(List.of(
                UserFileShare.builder().id(9L).fileId(1L).sharedWithUserId(3L).sharedWithEmail("a@test.com")
                        .permission(SharePermission.READ).createdBy(1L).build()));

        List<FileDTO> result = fileService.browse().listFavorites(5L);

        assertThat(result).extracting(dto -> dto.metadata().sharedWithUserCount()).containsExactly(1, 0);
        verify(userFileShareRepository, never()).findByFileId(anyLong());
    }

    @Test
    void downloadFile_stampsLastAccessedAtOnActualDownload() {
        FileEntity file = fileAt(1L, "doc.txt");
        assertThat(file.getLastAccessedAt()).isNull();
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        fileService.download().downloadFile(1L);

        assertThat(file.getLastAccessedAt()).isNotNull();
        verify(fileRepository).save(file);
    }

    @Test
    void listRecent_ordersByMostRecentlyAccessedFirst() {
        FileEntity recent = fileAt(1L, "nuevo.txt");
        recent.setLastAccessedAt(LocalDateTime.now());
        FileEntity older = fileAt(2L, "viejo.txt");
        older.setLastAccessedAt(LocalDateTime.now().minusDays(1));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(
                eq(5L), anyInt())).thenReturn(List.of(recent, older));

        List<FileDTO> result = fileService.browse().listRecent(5L, 20);

        assertThat(result).extracting(FileDTO::id).containsExactly("1", "2");
    }

    @Test
    void listRecent_excludesFilesNeverAccessed() {
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(
                eq(5L), anyInt())).thenReturn(List.of());

        List<FileDTO> result = fileService.browse().listRecent(5L, 20);

        assertThat(result).isEmpty();
    }

    @Test
    void listRecent_batchesTheShareCountLookupInsteadOfOneQueryPerFile() {
        FileEntity recent = fileAt(1L, "nuevo.txt");
        recent.setLastAccessedAt(LocalDateTime.now());
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(
                eq(5L), anyInt())).thenReturn(List.of(recent));
        when(userFileShareRepository.findByFileIdIn(List.of(1L))).thenReturn(List.of());

        fileService.browse().listRecent(5L, 20);

        verify(userFileShareRepository).findByFileIdIn(List.of(1L));
        verify(userFileShareRepository, never()).findByFileId(anyLong());
    }

    @Test
    void listRecent_usesDefaultLimitWhenNoneProvided() {
        ArgumentCaptor<Integer> limitCaptor = ArgumentCaptor.forClass(Integer.class);
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(
                anyLong(), limitCaptor.capture())).thenReturn(List.of());

        fileService.browse().listRecent(5L, null);

        assertThat(limitCaptor.getValue()).isEqualTo(20);
    }

    private FileEntity fileAt(Long id, String filename) {
        try {
            Path path = tempDir.resolve(filename);
            if (!Files.exists(path)) {
                Files.writeString(path, "contenido de prueba");
            }
            return FileEntity.builder()
                    .id(id)
                    .workspaceId(5L)
                    .parentId(2L)
                    .name(filename)
                    .type(FileType.FILE)
                    .location(path.toString())
                    .build();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
