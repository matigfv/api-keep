package api.m2.file.unit.service;

import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.shared.EventType;
import api.m2.file.domain.sharing.SharePermission;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.application.files.FileDTOMapper;
import api.m2.file.domain.files.FileType;
import api.m2.file.dto.files.FileDTO;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TrashTest {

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
    void deleteNode_softDeletesWithoutTouchingDisk() throws IOException {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        Files.writeString(Path.of(file.getLocation()), "contenido");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(List.of());

        fileService.trash().deleteNode(1L);

        assertThat(file.getDeletedAt()).isNotNull();
        assertThat(Files.exists(Path.of(file.getLocation()))).isTrue();
        verify(fileRepository).saveAll(List.of(file));
        verifyPublishedEvent(EventType.FILE_DELETED);
    }

    @Test
    void deleteNode_cascadesToDescendantsOfAFolder() {
        FileEntity folder = folderAt(1L, "Fotos", 2L);
        FileEntity child = fileAt(2L, "a.txt", 1L);
        FileEntity grandchild = fileAt(3L, "b.txt", 1L);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(List.of(child, grandchild));

        fileService.trash().deleteNode(1L);

        assertThat(folder.getDeletedAt()).isNotNull();
        assertThat(child.getDeletedAt()).isNotNull();
        assertThat(grandchild.getDeletedAt()).isNotNull();
    }

    @Test
    void deleteNode_throwsWhenAlreadyInTrash() {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        file.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        assertThatThrownBy(() -> fileService.trash().deleteNode(1L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void restoreNode_clearsDeletedAtAndCascadesToDescendants() {
        LocalDateTime deletedAt = LocalDateTime.now().minusHours(2);
        FileEntity folder = folderAt(1L, "Fotos", 2L);
        folder.setDeletedAt(deletedAt);
        FileEntity child = fileAt(2L, "a.txt", 1L);
        child.setDeletedAt(deletedAt);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(child));

        fileService.trash().restoreNode(1L);

        assertThat(folder.getDeletedAt()).isNull();
        assertThat(child.getDeletedAt()).isNull();
        verifyPublishedEvent(EventType.FILE_ADDED);
    }

    @Test
    void restoreNode_throwsWhenNotInTrash() {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        assertThatThrownBy(() -> fileService.trash().restoreNode(1L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void restoreNode_throwsWhenTheNodeDoesNotExist() {
        when(fileRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileService.trash().restoreNode(99L)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void listTrash_returnsOnlyDeletedItems() {
        FileEntity trashed = fileAt(1L, "doc.txt", 2L);
        trashed.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(trashed));

        List<FileDTO> result = fileService.trash().listTrash(5L);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo("1");
        verify(workspaceService).verifyUserIsMemberOfWorkspace(5L, 1L);
    }

    @Test
    void listTrash_batchesTheShareCountLookupInsteadOfOneQueryPerFile() {
        FileEntity first = fileAt(1L, "a.txt", 2L);
        first.setDeletedAt(LocalDateTime.now());
        FileEntity second = fileAt(2L, "b.txt", 2L);
        second.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(first, second));
        when(userFileShareRepository.findByFileIdIn(List.of(1L, 2L))).thenReturn(List.of(
                UserFileShare.builder().id(9L).fileId(1L).sharedWithUserId(3L).sharedWithEmail("a@test.com")
                        .permission(SharePermission.READ).createdBy(1L).build()));

        List<FileDTO> result = fileService.trash().listTrash(5L);

        assertThat(result).extracting(dto -> dto.metadata().sharedWithUserCount()).containsExactly(1, 0);
        verify(userFileShareRepository, never()).findByFileId(anyLong());
    }

    @Test
    void purgeExpiredTrash_removesFileFromDiskAndDatabase() throws IOException {
        FileEntity expired = fileAt(1L, "old.txt", 2L);
        Files.writeString(Path.of(expired.getLocation()), "contenido");
        when(fileRepository.findByDeletedAtBefore(any())).thenReturn(List.of(expired));

        fileService.trash().purgeExpiredTrash();

        assertThat(Files.exists(Path.of(expired.getLocation()))).isFalse();
        verify(fileRepository).delete(expired);
    }

    @Test
    void purgeExpiredTrash_deletesDeeperPathsBeforeShallowerOnes() throws IOException {
        Path parentDir = tempDir.resolve("Carpeta");
        Files.createDirectory(parentDir);
        Path childFile = parentDir.resolve("archivo.txt");
        Files.writeString(childFile, "contenido");

        FileEntity folder = FileEntity.builder()
                .id(1L).workspaceId(5L).parentId(2L).name("Carpeta").type(FileType.FOLDER)
                .location(parentDir.toString()).build();
        FileEntity file = FileEntity.builder()
                .id(2L).workspaceId(5L).parentId(1L).name("archivo.txt").type(FileType.FILE)
                .location(childFile.toString()).build();

        when(fileRepository.findByDeletedAtBefore(any())).thenReturn(List.of(folder, file));

        fileService.trash().purgeExpiredTrash();

        assertThat(Files.exists(parentDir)).isFalse();
        assertThat(Files.exists(childFile)).isFalse();
    }

    @Test
    void purgeExpiredTrash_doesNothingWhenNothingIsExpired() {
        when(fileRepository.findByDeletedAtBefore(any())).thenReturn(List.of());

        fileService.trash().purgeExpiredTrash();

        verify(fileRepository, never()).delete(any());
    }

    @Test
    void purgeNode_removesATrashedFileFromDiskAndDatabaseImmediately() throws IOException {
        FileEntity trashed = fileAt(1L, "old.txt", 2L);
        Files.writeString(Path.of(trashed.getLocation()), "contenido");
        trashed.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findById(1L)).thenReturn(Optional.of(trashed));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(trashed));

        fileService.trash().purgeNode(1L);

        assertThat(Files.exists(Path.of(trashed.getLocation()))).isFalse();
        verify(fileRepository).delete(trashed);
        verifyPublishedEvent(EventType.FILE_DELETED);
    }

    @Test
    void purgeNode_cascadesToTrashedDescendantsOfAFolder() {
        LocalDateTime deletedAt = LocalDateTime.now();
        FileEntity folder = folderAt(1L, "Fotos", 2L);
        folder.setDeletedAt(deletedAt);
        FileEntity child = fileAt(2L, "a.txt", 1L);
        child.setDeletedAt(deletedAt);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(child));

        fileService.trash().purgeNode(1L);

        verify(fileRepository).delete(folder);
        verify(fileRepository).delete(child);
    }

    @Test
    void purgeNode_throwsWhenTheNodeIsNotInTrash() {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        assertThatThrownBy(() -> fileService.trash().purgeNode(1L)).isInstanceOf(BusinessException.class);
        verify(fileRepository, never()).delete(any());
    }

    @Test
    void purgeNode_throwsWhenTheNodeDoesNotExist() {
        when(fileRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fileService.trash().purgeNode(99L)).isInstanceOf(EntityNotFoundException.class);
    }

    private void verifyPublishedEvent(EventType expectedType) {
        ArgumentCaptor<FileTreeChangedEvent> captor = ArgumentCaptor.forClass(FileTreeChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().eventType()).isEqualTo(expectedType);
    }

    @Test
    void renameNode_alsoRelocatesWhatIsInTheTrash() throws IOException {
        FileEntity folder = folderAt(1L, "Fotos", 2L);
        FileEntity trashed = trashedInside(folder);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(List.of(folder));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(trashed));

        fileService.organization().renameNode(1L, "Viajes");

        assertThat(Path.of(trashed.getLocation())).isEqualTo(tempDir.resolve("Viajes").resolve("a.txt")).exists();
    }

    @Test
    void moveNode_alsoRelocatesWhatIsInTheTrash() throws IOException {
        FileEntity folder = folderAt(1L, "Fotos", 2L);
        FileEntity destination = folderAt(3L, "Archivo", 2L);
        Files.createDirectories(Path.of(destination.getLocation()));
        FileEntity trashed = trashedInside(folder);
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));
        when(fileRepository.findById(3L)).thenReturn(Optional.of(destination));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNull(5L)).thenReturn(List.of(folder, destination));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(trashed));

        fileService.organization().moveNode(1L, 3L);

        assertThat(Path.of(trashed.getLocation()))
                .isEqualTo(tempDir.resolve("Archivo").resolve("Fotos").resolve("a.txt")).exists();
    }

    @Test
    void trashedNodesCannotBeReadEvenBySomeoneTheyWereSharedWith() {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        file.setDeletedAt(LocalDateTime.now());
        FileEntity folder = folderAt(4L, "Fotos", 2L);
        folder.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findById(4L)).thenReturn(Optional.of(folder));

        assertThatThrownBy(() -> fileService.download().downloadFile(1L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.download().getThumbnail(1L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.browse().getSubtree(4L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.organization().suggestExpiration(1L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.browse().getActivity(1L)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void listSharedWithMe_leavesOutWhatIsInTheTrash() {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        file.setDeletedAt(LocalDateTime.now());
        when(userFileShareRepository.findActiveBySharedWithUserId(anyLong(), any()))
                .thenReturn(List.of(UserFileShare.builder().fileId(1L).build()));
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        assertThat(fileService.browse().listSharedWithMe()).isEmpty();
    }

    @Test
    void nothingCanBeAddedToAFolderInTheTrash() {
        FileEntity folder = folderAt(4L, "Fotos", 2L);
        folder.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findById(4L)).thenReturn(Optional.of(folder));

        assertThatThrownBy(() -> fileService.upload().createFolder(5L, 4L, "Nueva")).isInstanceOf(EntityNotFoundException.class);
        assertThat(Files.exists(Path.of(folder.getLocation()).resolve("Nueva"))).isFalse();
    }

    @Test
    void trashedNodesCannotBeChanged() {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        file.setDeletedAt(LocalDateTime.now());
        FileEntity folder = folderAt(4L, "Fotos", 2L);
        folder.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));
        when(fileRepository.findById(4L)).thenReturn(Optional.of(folder));

        assertThatThrownBy(() -> fileService.organization().renameNode(1L, "otro.txt")).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.organization().moveNode(1L, 4L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.organization().setFavorite(1L, true)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.organization().setFolderCustomization(4L, "red", "star"))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> fileService.organization().setExpiration(1L, LocalDate.now()))
                .isInstanceOf(EntityNotFoundException.class);
        verify(fileRepository, never()).save(any());
        assertThat(Path.of(file.getLocation())).exists();
    }

    @Test
    void movingAFolderIntoItsOwnTrashedSubfolderIsABusinessError() {
        FileEntity folder = folderAt(1L, "Fotos", 2L);
        FileEntity trashed = folderAt(4L, "Viejas", 1L);
        trashed.setDeletedAt(LocalDateTime.now());
        when(fileRepository.findById(1L)).thenReturn(Optional.of(folder));
        when(fileRepository.findById(4L)).thenReturn(Optional.of(trashed));
        when(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(5L)).thenReturn(List.of(trashed));

        assertThatThrownBy(() -> fileService.organization().moveNode(1L, 4L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void expiryRemindersSkipTrashedFiles() {
        FileEntity file = fileAt(1L, "doc.txt", 2L);
        file.setDeletedAt(LocalDateTime.now());
        UserFileShare share = UserFileShare.builder().id(9L).fileId(1L).build();
        when(userFileShareRepository.findByExpiresAtBetweenAndExpiryReminderSentAtIsNull(any(), any()))
                .thenReturn(List.of(share));
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file));

        fileService.shareExpiry().sendExpiringShareReminders();

        verify(eventPublisher, never()).publishEvent(any(Object.class));
        assertThat(share.getExpiryReminderSentAt()).isNull();
    }

    private FileEntity trashedInside(FileEntity folder) throws IOException {
        Files.createDirectories(Path.of(folder.getLocation()));
        Path path = Files.writeString(Path.of(folder.getLocation()).resolve("a.txt"), "contenido");
        FileEntity trashed = fileAt(9L, "b.txt", folder.getId());
        trashed.setLocation(path.toString());
        trashed.setDeletedAt(LocalDateTime.now());
        return trashed;
    }

    private FileEntity fileAt(Long id, String filename, Long parentId) {
        try {
            Path path = tempDir.resolve(filename);
            if (!Files.exists(path)) {
                Files.writeString(path, "contenido de prueba");
            }
            return FileEntity.builder()
                    .id(id)
                    .workspaceId(5L)
                    .parentId(parentId)
                    .name(filename)
                    .type(FileType.FILE)
                    .location(path.toString())
                    .build();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private FileEntity folderAt(Long id, String name, Long parentId) {
        return FileEntity.builder()
                .id(id)
                .workspaceId(5L)
                .parentId(parentId)
                .name(name)
                .type(FileType.FOLDER)
                .location(tempDir.resolve(name).toString())
                .build();
    }
}
