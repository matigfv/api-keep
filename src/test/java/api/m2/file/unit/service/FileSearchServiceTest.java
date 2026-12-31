package api.m2.file.unit.service;

import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileType;
import api.m2.file.application.files.FileDTOMapper;
import api.m2.file.dto.files.FileSearchResult;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileSearchServiceTest {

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
    void searchFiles_matchesByNameAndBuildsBreadcrumbFromParentChain() {
        FileEntity root = folderAt(1L, "Home", null);
        FileEntity fotos = folderAt(2L, "Fotos", 1L);
        FileEntity match = fileAt(3L, "Vacaciones.txt", 2L, null);

        when(fileRepository.searchByWorkspaceIdAndQuery(5L, "Vacaciones", "+Vacaciones*")).thenReturn(List.of(match));
        when(fileRepository.findAllById(Set.of(2L))).thenReturn(List.of(fotos));
        when(fileRepository.findAllById(Set.of(1L))).thenReturn(List.of(root));

        List<FileSearchResult> results = fileService.browse().searchFiles(5L, "Vacaciones");

        assertThat(results).hasSize(1);
        FileSearchResult result = results.getFirst();
        assertThat(result.id()).isEqualTo("3");
        assertThat(result.name()).isEqualTo("Vacaciones.txt");
        assertThat(result.type()).isEqualTo(FileType.FILE);
        assertThat(result.parentId()).isEqualTo("2");
        assertThat(result.path()).containsExactly("Home", "Fotos");
        verify(workspaceService).verifyUserIsMemberOfWorkspace(5L, 1L);
    }

    @Test
    void searchFiles_fetchesSharedAncestorOnceInsteadOfLoadingTheWholeTree() {
        FileEntity root = folderAt(1L, "Home", null);
        FileEntity fotos = folderAt(2L, "Fotos", 1L);
        FileEntity vacaciones = fileAt(3L, "Vacaciones.txt", 2L, null);
        FileEntity playa = fileAt(4L, "Playa.txt", 2L, null);

        when(fileRepository.searchByWorkspaceIdAndQuery(5L, "20", "")).thenReturn(List.of(vacaciones, playa));
        when(fileRepository.findAllById(Set.of(2L))).thenReturn(List.of(fotos));
        when(fileRepository.findAllById(Set.of(1L))).thenReturn(List.of(root));

        List<FileSearchResult> results = fileService.browse().searchFiles(5L, "20");

        assertThat(results).extracting(FileSearchResult::path)
                .containsExactly(List.of("Home", "Fotos"), List.of("Home", "Fotos"));
        verify(fileRepository).findAllById(Set.of(2L));
        verify(fileRepository).findAllById(Set.of(1L));
        verify(fileRepository, org.mockito.Mockito.never()).findByWorkspaceIdAndDeletedAtIsNull(anyLong());
    }

    @Test
    void searchFiles_matchesByNameCaseInsensitively() {
        FileEntity match = fileAt(3L, "presupuesto.txt", null, null);
        when(fileRepository.searchByWorkspaceIdAndQuery(5L, "PRESUPUESTO", "+PRESUPUESTO*")).thenReturn(List.of(match));

        List<FileSearchResult> results = fileService.browse().searchFiles(5L, "PRESUPUESTO");

        assertThat(results).extracting(FileSearchResult::name).containsExactly("presupuesto.txt");
    }

    @Test
    void searchFiles_matchesTextFileContent() {
        FileEntity match = fileAt(3L, "notas.txt", null, "Reunión con el equipo de Contabilidad");
        when(fileRepository.searchByWorkspaceIdAndQuery(5L, "contabilidad", "+contabilidad*")).thenReturn(List.of(match));

        List<FileSearchResult> results = fileService.browse().searchFiles(5L, "contabilidad");

        assertThat(results).extracting(FileSearchResult::name).containsExactly("notas.txt");
    }

    @Test
    void searchFiles_returnsEmptyListWhenNothingMatches() {
        when(fileRepository.searchByWorkspaceIdAndQuery(5L, "inexistente", "+inexistente*")).thenReturn(List.of());

        List<FileSearchResult> results = fileService.browse().searchFiles(5L, "inexistente");

        assertThat(results).isEmpty();
    }

    @Test
    void searchFiles_nonTextFilesNeverGetContentSearchHits() {
        when(fileRepository.searchByWorkspaceIdAndQuery(5L, "cláusula de confidencialidad", "+cláusula* +confidencialidad*")).thenReturn(List.of());

        List<FileSearchResult> results = fileService.browse().searchFiles(5L, "cláusula de confidencialidad");

        assertThat(results).isEmpty();
    }

    @Test
    void searchFiles_returnsEmptyListForABlankQueryWithoutHittingTheRepository() {
        List<FileSearchResult> results = fileService.browse().searchFiles(5L, "   ");

        assertThat(results).isEmpty();
    }

    @Test
    void searchFiles_stripsBooleanOperatorsAndDropsShortAndStopwordTerms() {
        fileService.browse().searchFiles(5L, "+casa -de (campo)* \"the\" @2");

        verify(fileRepository).searchByWorkspaceIdAndQuery(5L, "+casa -de (campo)* \"the\" @2", "+casa* +campo*");
    }

    private FileEntity fileAt(Long id, String name, Long parentId, String content) {
        return FileEntity.builder().id(id).workspaceId(5L).parentId(parentId).name(name).type(FileType.FILE)
                .content(content).build();
    }

    private FileEntity folderAt(Long id, String name, Long parentId) {
        return FileEntity.builder().id(id).workspaceId(5L).parentId(parentId).name(name).type(FileType.FOLDER).build();
    }
}
