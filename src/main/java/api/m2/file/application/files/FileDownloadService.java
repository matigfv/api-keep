package api.m2.file.application.files;

import api.m2.file.application.files.thumbnail.ThumbnailService;
import api.m2.file.application.identity.UserService;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.FileType;
import api.m2.file.domain.files.StorageAdapter;
import api.m2.file.dto.files.DownloadableFile;
import api.m2.file.shared.exception.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FileDownloadService {

    private final FileRepository fileRepository;
    private final StorageAdapter storageAdapter;
    private final UserService userService;
    private final ThumbnailService thumbnailService;
    private final FileAccess fileAccess;
    private final FileTree fileTree;

    public DownloadableFile downloadFile(Long id) {
        return download(fileAccess.requireWithReadAccess(id, userService.getMe().id()));
    }

    public DownloadableFile download(FileEntity file) {
        FileAccess.requireNotTrashed(file);
        Path location = fileTree.validateWithinBasePath(Path.of(file.getLocation()));

        if (file.getType() == FileType.FOLDER) {
            return downloadFolder(file, location);
        }

        if (!storageAdapter.isRegularFile(location.toString())) {
            throw new EntityNotFoundException("El archivo no existe en el disco: " + location);
        }

        file.setLastAccessedAt(LocalDateTime.now());
        fileRepository.save(file);

        DownloadableFile.Body body = out -> storageAdapter.copyFileTo(location.toString(), out);

        String contentType = file.getContentType() != null ? file.getContentType() : fileTree.resolveContentType(location);

        return DownloadableFile.builder()
                .body(body)
                .filename(file.getName())
                .contentType(contentType)
                .build();
    }

    /** Unlike a download, showing a thumbnail does not count as opening the file. */
    public Path getThumbnail(Long id) {
        return thumbnailService.thumbnail(FileAccess.requireNotTrashed(fileAccess.requireWithReadAccess(id, userService.getMe().id())));
    }

    private DownloadableFile downloadFolder(FileEntity folder, Path location) {
        if (!storageAdapter.isDirectory(location.toString())) {
            throw new EntityNotFoundException("La carpeta no existe en el disco: " + location);
        }

        Set<String> includedRelativePaths = fileTree.collectSubtree(
                        folder, fileRepository.findByWorkspaceIdAndDeletedAtIsNull(folder.getWorkspaceId()))
                .stream()
                .filter(node -> !node.getId().equals(folder.getId()))
                .map(node -> location.relativize(Path.of(node.getLocation())).toString().replace('\\', '/'))
                .collect(Collectors.toSet());

        DownloadableFile.Body body = out -> storageAdapter.zipDirectory(location.toString(), includedRelativePaths, out);

        return DownloadableFile.builder()
                .body(body)
                .filename(folder.getName() + ".zip")
                .contentType("application/zip")
                .build();
    }
}
