package api.m2.file.application.files;

import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.StringUtils;
import api.m2.file.application.files.ocr.SearchableContent;
import api.m2.file.application.identity.UserService;
import api.m2.file.application.identity.WorkspaceService;
import api.m2.file.domain.files.FileActivityAction;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.FileType;
import api.m2.file.domain.files.OcrStatus;
import api.m2.file.domain.files.StorageAdapter;
import api.m2.file.domain.shared.EventType;
import api.m2.file.dto.files.FileDTO;
import api.m2.file.dto.files.UploadedFile;
import api.m2.file.event.files.FileTreeChangedEvent;
import api.m2.file.event.files.PdfUploadedEvent;
import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.shared.exception.EntityAlreadyExistsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileUploadService {

    private static final String CHECKSUM_ALGORITHM = "SHA-256";
    private static final Set<String> TEXT_SEARCHABLE_EXTENSIONS = Set.of(".txt", ".md");
    private static final Set<String> OCR_EXTENSIONS = Set.of(".pdf", ".jpg", ".jpeg", ".png");

    private final FileRepository fileRepository;
    private final StorageProperties storageProperties;
    private final StorageAdapter storageAdapter;
    private final UserService userService;
    private final WorkspaceService workspaceService;
    private final ApplicationEventPublisher eventPublisher;
    private final FileActivityLogService fileActivityLogService;
    private final FileTree fileTree;
    private final FileResponses fileResponses;

    @Transactional(rollbackFor = Exception.class)
    public FileDTO uploadFile(Long workspaceId, Long parentId, UploadedFile file) {
        validateUploadableFile(file);

        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());
        validateWorkspaceQuota(workspaceId, file.size());

        FileEntity parent = fileTree.resolveParent(workspaceId, parentId, owner);
        return store(parent, owner.id(), owner.email(), file);
    }

    /** Upload on behalf of a connection: the caller has already checked it may write in the folder. */
    public FileDTO storeUpload(FileEntity parent, Long ownerId, String actor, UploadedFile file) {
        validateUploadableFile(file);
        validateWorkspaceQuota(parent.getWorkspaceId(), file.size());
        return store(parent, ownerId, actor, file);
    }

    private FileDTO store(FileEntity parent, Long ownerId, String actor, UploadedFile file) {
        Long workspaceId = parent.getWorkspaceId();
        Path targetDirectory = Path.of(parent.getLocation());

        String originalFilename = Path.of(Objects.requireNonNull(file.originalFilename())).getFileName().toString();
        String filename = StringUtils.capitalize(StringUtils.lowerCase(originalFilename, Locale.ROOT));
        Path namedTarget = fileTree.validateWithinBasePath(targetDirectory.resolve(filename));
        fileTree.verifyNameIsFree(parent.getId(), filename);
        Path target = fileRepository.existsByLocationAndDeletedAtIsNotNull(namedTarget.toString())
                ? namedTarget.resolveSibling(UUID.randomUUID() + "-" + filename)
                : namedTarget;

        MessageDigest digest = newChecksumDigest();
        try (var input = new DigestInputStream(file.open(), digest)) {
            storageAdapter.storeNew(target.toString(), input);
        } catch (FileAlreadyExistsException e) {
            throw new BusinessException("Ya existe un archivo con el nombre '" + filename + "' en ese destino");
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el archivo: " + target, e);
        }
        String checksum = HexFormat.of().formatHex(digest.digest());

        fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndChecksum(workspaceId, checksum)
                .ifPresent(duplicate -> {
                    deleteQuietly(target);
                    throw new EntityAlreadyExistsException(
                            "El contenido ya existe en este workspace como '%s'".formatted(duplicate.getName()));
                });

        String contentType = file.contentType() != null ? file.contentType() : fileTree.resolveContentType(target);
        String searchableContent = extractSearchableContent(file, filename);

        LocalDateTime now = LocalDateTime.now();
        FileEntity entity = FileEntity.builder()
                .parentId(parent.getId())
                .ownerId(ownerId)
                .workspaceId(workspaceId)
                .name(filename)
                .type(FileType.FILE)
                .size(file.size())
                .contentType(contentType)
                .checksum(checksum)
                .content(searchableContent)
                .ocrStatus(isOcrReadable(filename) ? OcrStatus.PENDING : null)
                .location(target.toString())
                .createdAt(now)
                .updatedAt(now)
                .build();
        fileRepository.save(entity);
        if (entity.getOcrStatus() == OcrStatus.PENDING) {
            eventPublisher.publishEvent(PdfUploadedEvent.builder()
                    .fileId(entity.getId())
                    .build());
        }

        FileDTO response = fileResponses.toResponseNode(entity);
        eventPublisher.publishEvent(FileTreeChangedEvent.builder()
                .workspaceId(workspaceId)
                .eventType(EventType.FILE_ADDED)
                .file(response)
                .build());
        fileActivityLogService.record(entity.getId(), workspaceId, FileActivityAction.UPLOADED,
                entity.getName(), ownerId, actor, null);
        return response;
    }

    private String extractSearchableContent(UploadedFile file, String filename) {
        String lowerName = StringUtils.toRootLowerCase(filename);
        boolean isTextSearchable = TEXT_SEARCHABLE_EXTENSIONS.stream().anyMatch(lowerName::endsWith);
        if (!isTextSearchable) {
            return null;
        }

        try (var input = file.open()) {
            return SearchableContent.fit(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.warn("No se pudo extraer el contenido de texto de '{}' para búsqueda", filename, e);
            return null;
        }
    }

    private void validateUploadableFile(UploadedFile file) {
        if (file.size() > storageProperties.maxFileSize().toBytes()) {
            throw new BusinessException(
                    "El archivo supera el tamaño máximo permitido de " + storageProperties.maxFileSize().toMegabytes() + "MB");
        }

        String contentType = StringUtils.toRootLowerCase(file.contentType());
        String filename = StringUtils.toRootLowerCase(file.originalFilename());
        if (Strings.CS.startsWithAny(contentType, "video/", "image/svg") || Strings.CS.endsWith(filename, ".svg")) {
            throw new BusinessException("No se permite subir videos ni imágenes SVG");
        }
    }

    private static boolean isOcrReadable(String filename) {
        String lowerName = StringUtils.toRootLowerCase(filename);
        return OCR_EXTENSIONS.stream().anyMatch(lowerName::endsWith);
    }

    private void validateWorkspaceQuota(Long workspaceId, long incomingFileSize) {
        long quotaBytes = storageProperties.workspaceQuota().toBytes();
        long currentUsage = fileRepository.sumSizeByWorkspaceIdAndDeletedAtIsNull(workspaceId);

        if (currentUsage + incomingFileSize > quotaBytes) {
            throw new BusinessException(
                    "El workspace superó la cuota de almacenamiento de " + storageProperties.workspaceQuota().toMegabytes() + "MB");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO createFolder(Long workspaceId, Long parentId, String name) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        FileEntity parent = fileTree.resolveParent(workspaceId, parentId, owner);
        String folderName = Path.of(name).getFileName().toString();
        Path target = fileTree.validateWithinBasePath(Path.of(parent.getLocation()).resolve(folderName));

        if (storageAdapter.exists(target.toString())) {
            throw new BusinessException("Ya existe un archivo con el nombre '" + folderName + "' en ese destino");
        }

        try {
            storageAdapter.createDirectories(target.toString());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo crear la carpeta: " + target, e);
        }

        LocalDateTime now = LocalDateTime.now();
        FileEntity entity = FileEntity.builder()
                .parentId(parent.getId())
                .ownerId(owner.id())
                .workspaceId(workspaceId)
                .name(folderName)
                .type(FileType.FOLDER)
                .location(target.toString())
                .createdAt(now)
                .updatedAt(now)
                .build();
        fileRepository.save(entity);

        FileDTO response = fileResponses.toResponseNode(entity);
        eventPublisher.publishEvent(FileTreeChangedEvent.builder()
                .workspaceId(workspaceId)
                .eventType(EventType.FILE_ADDED)
                .file(response)
                .build());
        return response;
    }

    private static MessageDigest newChecksumDigest() {
        try {
            return MessageDigest.getInstance(CHECKSUM_ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo de checksum no disponible: " + CHECKSUM_ALGORITHM, e);
        }
    }

    private void deleteQuietly(Path path) {
        try {
            storageAdapter.deleteIfExists(path.toString());
        } catch (IOException e) {
            log.warn("No se pudo limpiar el archivo duplicado '{}'", path, e);
        }
    }
}
