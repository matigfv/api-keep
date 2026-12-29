package api.m2.file.service;

import api.m2.file.clients.identity.response.UserMe;
import api.m2.file.configuration.properties.StorageProperties;
import api.m2.file.entity.AppFileShare;
import api.m2.file.entity.FileEntity;
import api.m2.file.entity.UserFileShare;
import api.m2.file.enums.EventType;
import api.m2.file.enums.FileActivityAction;
import api.m2.file.enums.FileType;
import api.m2.file.enums.OcrStatus;
import api.m2.file.enums.SharePermission;
import api.m2.file.events.PdfUploadedEvent;
import api.m2.file.exceptions.BusinessException;
import api.m2.file.exceptions.EntityAlreadyExistsException;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.exceptions.PermissionDeniedException;
import api.m2.file.exceptions.ServiceException;
import api.m2.file.mappers.FileActivityMapper;
import api.m2.file.mappers.FileDTOMapper;
import api.m2.file.record.DownloadableFile;
import api.m2.file.record.FileActivityResponse;
import api.m2.file.record.FileDTO;
import api.m2.file.record.FileSearchResult;
import api.m2.file.record.WorkspaceUsageResponse;
import api.m2.file.record.events.FileTreeChangedEvent;
import api.m2.file.record.events.UserFileShareEvent;
import api.m2.file.repository.AppFileShareRepository;
import api.m2.file.repository.FileActivityRepository;
import api.m2.file.repository.FileRepository;
import api.m2.file.repository.UserFileShareRepository;
import api.m2.file.service.ocr.SearchableContent;
import api.m2.file.service.storage.StorageAdapter;
import api.m2.file.service.thumbnail.ThumbnailService;
import api.m2.file.service.workspace.WorkspaceService;
import api.m2.file.service.api.ApiRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    private static final String ROOT_PATH = "Home";
    private static final String CHECKSUM_ALGORITHM = "SHA-256";
    private static final int TRASH_RETENTION_DAYS = 1;
    private static final int DEFAULT_RECENT_LIMIT = 20;
    private static final int EXPIRING_WINDOW_DAYS = 60;
    private static final Set<String> TEXT_SEARCHABLE_EXTENSIONS = Set.of(".txt", ".md");
    private static final Set<SharePermission> READ_GRANTING_PERMISSIONS =
            EnumSet.of(SharePermission.READ, SharePermission.READ_WRITE);
    private static final Set<SharePermission> WRITE_GRANTING_PERMISSIONS =
            EnumSet.of(SharePermission.WRITE, SharePermission.READ_WRITE);
    private static final int FULLTEXT_MIN_TERM_LENGTH = 3;
    private static final Set<String> FULLTEXT_STOPWORDS = Set.of("about", "are", "com", "for", "from", "how",
            "that", "the", "this", "was", "what", "when", "where", "who", "will", "with", "und", "www");
    private static final String RESTRICTED_WRITER_APP = "eva-client";
    private static final Duration EXPIRING_SHARE_REMINDER_WINDOW = Duration.ofHours(24);

    private final FileRepository fileRepository;
    private final AppFileShareRepository appFileShareRepository;
    private final UserFileShareRepository userFileShareRepository;
    private final StorageProperties storageProperties;
    private final StorageAdapter storageAdapter;
    private final FileDTOMapper fileDTOMapper;
    private final UserService userService;
    private final WorkspaceService workspaceService;
    private final SourceAppResolver sourceAppResolver;
    private final ApplicationEventPublisher eventPublisher;
    private final FileActivityRepository fileActivityRepository;
    private final FileActivityMapper fileActivityMapper;
    private final FileActivityLogService fileActivityLogService;
    private final ApiRegistry apiRegistry;
    private final ThumbnailService thumbnailService;

    private void verifyAccess(FileEntity file, Long userId, Set<SharePermission> permissionsGrantingAccess) {
        try {
            workspaceService.verifyUserIsMemberOfWorkspace(file.getWorkspaceId(), userId);
        } catch (PermissionDeniedException nativeAccessDenied) {
            boolean hasAppShareAccess = sourceAppResolver.resolveCallingApp()
                    .flatMap(apiRegistry::idOf)
                    .flatMap(apiId -> appFileShareRepository.findByFileIdAndApiId(file.getId(), apiId))
                    .map(AppFileShare::getPermission)
                    .filter(permissionsGrantingAccess::contains)
                    .isPresent();

            if (!hasAppShareAccess && !hasUserShareAccess(file, userId, permissionsGrantingAccess)) {
                throw nativeAccessDenied;
            }
        }
    }

    private boolean hasUserShareAccess(FileEntity file, Long userId, Set<SharePermission> permissionsGrantingAccess) {
        LocalDateTime now = LocalDateTime.now();
        FileEntity current = file;
        while (current != null) {
            boolean grantsAccess = userFileShareRepository.findByFileIdAndSharedWithUserId(current.getId(), userId)
                    .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(now))
                    .map(UserFileShare::getPermission)
                    .filter(permissionsGrantingAccess::contains)
                    .isPresent();

            if (grantsAccess) {
                return true;
            }

            current = current.getParentId() != null
                    ? fileRepository.findById(current.getParentId()).orElse(null)
                    : null;
        }
        return false;
    }

    private void verifyReadAccess(FileEntity file, Long userId) {
        verifyAccess(file, userId, READ_GRANTING_PERMISSIONS);
    }

    private void verifyWriteAccess(FileEntity file, Long userId) {
        verifyAccess(file, userId, WRITE_GRANTING_PERMISSIONS);
    }

    private FileEntity requireFileWithReadAccess(Long id, Long userId) {
        FileEntity file = fileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el archivo con id " + id));
        verifyReadAccess(file, userId);
        return file;
    }

    private FileEntity requireFileWithWriteAccess(Long id, Long userId) {
        FileEntity file = fileRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró el archivo con id " + id));
        verifyWriteAccess(file, userId);
        return file;
    }

    public FileDTO getPersonalFolder(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        FileEntity root = getOrCreateRoot(workspaceId, owner);

        List<FileEntity> files = fileRepository.findByWorkspaceIdAndDeletedAtIsNull(workspaceId);

        var childrenByParentId = files.stream()
                .filter(file -> file.getParentId() != null)
                .collect(Collectors.groupingBy(FileEntity::getParentId));

        List<Long> allFileIds = files.stream().map(FileEntity::getId).toList();

        var shareWithByFileId = appFileShareRepository.findByFileIdIn(allFileIds)
                .stream()
                .collect(Collectors.groupingBy(AppFileShare::getFileId,
                        Collectors.mapping(apiRegistry::nameOf, Collectors.toList())));

        LocalDateTime activeCutoff = LocalDateTime.now();
        var sharedWithUserCountByFileId = userFileShareRepository.findByFileIdIn(allFileIds)
                .stream()
                .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(activeCutoff))
                .collect(Collectors.groupingBy(UserFileShare::getFileId, Collectors.counting()));

        return fileDTOMapper.toFileDTO(root, childrenByParentId, shareWithByFileId, sharedWithUserCountByFileId);
    }

    public FileDTO getSubtree(Long id) {
        FileEntity root = requireFileWithReadAccess(id, userService.getMe().id());

        return subtreeOf(root);
    }

    public FileDTO subtreeOf(FileEntity root) {
        return fileDTOMapper.toFileDTO(root, childrenByParentId(root.getWorkspaceId()), Map.of());
    }

    public WorkspaceUsageResponse getWorkspaceUsage(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        long usedBytes = fileRepository.sumSizeByWorkspaceIdAndDeletedAtIsNull(workspaceId);
        return WorkspaceUsageResponse.builder()
                .usedBytes(usedBytes)
                .quotaBytes(storageProperties.workspaceQuota().toBytes())
                .build();
    }

    private FileEntity getOrCreateRoot(Long workspaceId, UserMe owner) {
        return fileRepository.findByWorkspaceIdAndParentIdIsNull(workspaceId)
                .orElseGet(() -> {
                    LocalDateTime now = LocalDateTime.now();
                    FileEntity root = FileEntity.builder()
                            .ownerId(owner.id())
                            .workspaceId(workspaceId)
                            .name(ROOT_PATH)
                            .type(FileType.FOLDER)
                            .location("%s/%s".formatted(storageProperties.basePath(), workspaceId))
                            .createdAt(now)
                            .updatedAt(now)
                            .build();
                    return fileRepository.save(root);
                });
    }


    public DownloadableFile downloadFile(Long id) {
        return download(requireFileWithReadAccess(id, userService.getMe().id()));
    }

    public DownloadableFile download(FileEntity file) {
        Path location = validateWithinBasePath(Path.of(file.getLocation()));

        if (file.getType() == FileType.FOLDER) {
            return downloadFolder(file, location);
        }

        if (!storageAdapter.isRegularFile(location.toString())) {
            throw new EntityNotFoundException("El archivo no existe en el disco: " + location);
        }

        file.setLastAccessedAt(LocalDateTime.now());
        fileRepository.save(file);

        StreamingResponseBody body = out -> storageAdapter.copyFileTo(location.toString(), out);

        String contentType = file.getContentType() != null ? file.getContentType() : resolveContentType(location);

        return DownloadableFile.builder()
                .body(body)
                .filename(file.getName())
                .contentType(contentType)
                .build();
    }

    /** Unlike a download, showing a thumbnail does not count as opening the file. */
    public Path getThumbnail(Long id) {
        return thumbnailService.thumbnail(requireFileWithReadAccess(id, userService.getMe().id()));
    }

    private DownloadableFile downloadFolder(FileEntity folder, Path location) {
        if (!storageAdapter.isDirectory(location.toString())) {
            throw new EntityNotFoundException("La carpeta no existe en el disco: " + location);
        }

        Set<String> includedRelativePaths = collectSubtree(
                        folder, fileRepository.findByWorkspaceIdAndDeletedAtIsNull(folder.getWorkspaceId()))
                .stream()
                .filter(node -> !node.getId().equals(folder.getId()))
                .map(node -> location.relativize(Path.of(node.getLocation())).toString().replace('\\', '/'))
                .collect(Collectors.toSet());

        StreamingResponseBody body = out -> storageAdapter.zipDirectory(location.toString(), includedRelativePaths, out);

        return DownloadableFile.builder()
                .body(body)
                .filename(folder.getName() + ".zip")
                .contentType("application/zip")
                .build();
    }

    private String resolveContentType(Path location) {
        try {
            String contentType = storageAdapter.probeContentType(location.toString());
            return contentType != null ? contentType : "application/octet-stream";
        } catch (IOException e) {
            return "application/octet-stream";
        }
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

    @Transactional(rollbackFor = Exception.class)
    public FileDTO uploadFile(Long workspaceId, Long parentId, MultipartFile file) {
        validateUploadableFile(file);

        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());
        validateWorkspaceQuota(workspaceId, file.getSize());

        FileEntity parent = resolveParent(workspaceId, parentId, owner);
        verifyRestrictedAppCanWriteIn(parent.getId());
        return store(parent, owner.id(), owner.email(), file);
    }

    /** Upload on behalf of a connection: the caller has already checked it may write in the folder. */
    public FileDTO storeUpload(FileEntity parent, Long ownerId, String actor, MultipartFile file) {
        validateUploadableFile(file);
        validateWorkspaceQuota(parent.getWorkspaceId(), file.getSize());
        return store(parent, ownerId, actor, file);
    }

    private FileDTO store(FileEntity parent, Long ownerId, String actor, MultipartFile file) {
        Long workspaceId = parent.getWorkspaceId();
        Path targetDirectory = Path.of(parent.getLocation());

        String originalFilename = Path.of(Objects.requireNonNull(file.getOriginalFilename())).getFileName().toString();
        String filename = capitalize(originalFilename);
        Path namedTarget = validateWithinBasePath(targetDirectory.resolve(filename));
        verifyNameIsFree(parent.getId(), filename);
        Path target = fileRepository.existsByLocationAndDeletedAtIsNotNull(namedTarget.toString())
                ? namedTarget.resolveSibling(UUID.randomUUID() + "-" + filename)
                : namedTarget;

        MessageDigest digest = newChecksumDigest();
        try (var input = new DigestInputStream(file.getInputStream(), digest)) {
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

        String contentType = file.getContentType() != null ? file.getContentType() : resolveContentType(target);
        String searchableContent = extractSearchableContent(file, filename);

        LocalDateTime now = LocalDateTime.now();
        FileEntity entity = FileEntity.builder()
                .parentId(parent.getId())
                .ownerId(ownerId)
                .workspaceId(workspaceId)
                .name(filename)
                .type(FileType.FILE)
                .size(file.getSize())
                .contentType(contentType)
                .checksum(checksum)
                .content(searchableContent)
                .ocrStatus(filename.toLowerCase(Locale.ROOT).endsWith(".pdf") ? OcrStatus.PENDING : null)
                .location(target.toString())
                .createdAt(now)
                .updatedAt(now)
                .build();
        fileRepository.save(entity);
        if (entity.getOcrStatus() == OcrStatus.PENDING) {
            eventPublisher.publishEvent(new PdfUploadedEvent(entity.getId()));
        }

        FileDTO response = toResponseNode(entity);
        eventPublisher.publishEvent(new FileTreeChangedEvent(workspaceId, EventType.FILE_ADDED, response));
        fileActivityLogService.record(entity.getId(), workspaceId, FileActivityAction.UPLOADED,
                entity.getName(), ownerId, actor, null);
        return response;
    }

    private void verifyNameIsFree(Long parentId, String filename) {
        if (fileRepository.existsByParentIdAndNameAndDeletedAtIsNull(parentId, filename)) {
            throw new BusinessException("Ya existe un archivo con el nombre '" + filename + "' en ese destino");
        }
    }

    private static String capitalize(String filename) {
        if (filename.isEmpty()) {
            return filename;
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private String extractSearchableContent(MultipartFile file, String filename) {
        String lowerName = filename.toLowerCase(Locale.ROOT);
        boolean isTextSearchable = TEXT_SEARCHABLE_EXTENSIONS.stream().anyMatch(lowerName::endsWith);
        if (!isTextSearchable) {
            return null;
        }

        try {
            return SearchableContent.fit(new String(file.getBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.warn("No se pudo extraer el contenido de texto de '{}' para búsqueda", filename, e);
            return null;
        }
    }

    private void validateUploadableFile(MultipartFile file) {
        if (file.getSize() > storageProperties.maxFileSize().toBytes()) {
            throw new BusinessException(
                    "El archivo supera el tamaño máximo permitido de " + storageProperties.maxFileSize().toMegabytes() + "MB");
        }

        String contentType = file.getContentType();
        if (contentType != null && (contentType.startsWith("image/") || contentType.startsWith("video/"))) {
            throw new BusinessException("No se permite subir imágenes ni videos");
        }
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

        FileEntity parent = resolveParent(workspaceId, parentId, owner);
        verifyRestrictedAppCanWriteIn(parent.getId());
        String folderName = Path.of(name).getFileName().toString();
        Path target = validateWithinBasePath(Path.of(parent.getLocation()).resolve(folderName));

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

        FileDTO response = toResponseNode(entity);
        eventPublisher.publishEvent(new FileTreeChangedEvent(workspaceId, EventType.FILE_ADDED, response));
        return response;
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO renameNode(Long id, String name) {
        var actor = userService.getMe();
        FileEntity entity = requireFileWithWriteAccess(id, actor.id());
        verifyRestrictedAppCanWriteIn(entity.getParentId());

        if (entity.getParentId() == null) {
            throw new BusinessException("No se puede renombrar la carpeta raíz");
        }

        String oldName = entity.getName();
        String newName = Path.of(name).getFileName().toString();
        Path oldLocation = Path.of(entity.getLocation());
        Path newLocation = validateWithinBasePath(oldLocation.resolveSibling(newName));

        if (storageAdapter.exists(newLocation.toString())) {
            throw new BusinessException("Ya existe un archivo con el nombre '" + newName + "' en ese destino");
        }

        try {
            storageAdapter.move(oldLocation.toString(), newLocation.toString());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo renombrar: " + oldLocation, e);
        }

        LocalDateTime now = LocalDateTime.now();
        entity.setName(newName);
        entity.setLocation(newLocation.toString());
        entity.setUpdatedAt(now);

        if (entity.getType() == FileType.FOLDER) {
            relocateDescendants(entity, oldLocation, newLocation, now);
        }

        fileRepository.save(entity);

        FileDTO response = toResponseNode(entity);
        eventPublisher.publishEvent(new FileTreeChangedEvent(entity.getWorkspaceId(), EventType.FILE_UPDATED, response));
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.RENAMED,
                newName, actor.id(), actor.email(), "de '" + oldName + "'");
        return response;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteNode(Long id) {
        var actor = userService.getMe();
        FileEntity entity = requireFileWithWriteAccess(id, actor.id());
        verifyRestrictedAppCanWriteIn(entity.getParentId());

        if (entity.getParentId() == null) {
            throw new BusinessException("No se puede eliminar la carpeta raíz");
        }
        if (entity.getDeletedAt() != null) {
            throw new BusinessException("Ya está en la papelera");
        }

        List<FileEntity> subtree = collectSubtree(entity, fileRepository.findByWorkspaceIdAndDeletedAtIsNull(entity.getWorkspaceId()));
        LocalDateTime now = LocalDateTime.now();
        subtree.forEach(node -> node.setDeletedAt(now));
        fileRepository.saveAll(subtree);

        FileDTO deletedNode = FileDTO.builder().id(entity.getId().toString()).name(entity.getName()).build();
        eventPublisher.publishEvent(new FileTreeChangedEvent(entity.getWorkspaceId(), EventType.FILE_DELETED, deletedNode));
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.DELETED,
                entity.getName(), actor.id(), actor.email(), null);
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO restoreNode(Long id) {
        var actor = userService.getMe();
        FileEntity entity = requireFileWithWriteAccess(id, actor.id());
        verifyRestrictedAppCanWriteIn(entity.getParentId());

        if (entity.getDeletedAt() == null) {
            throw new BusinessException("El archivo no está en la papelera");
        }

        if (entity.getType() == FileType.FILE) {
            verifyNameIsFree(entity.getParentId(), entity.getName());
        }

        List<FileEntity> subtree = collectSubtree(entity, fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(entity.getWorkspaceId()));
        subtree.forEach(node -> node.setDeletedAt(null));
        fileRepository.saveAll(subtree);

        FileDTO response = toResponseNode(entity);
        eventPublisher.publishEvent(new FileTreeChangedEvent(entity.getWorkspaceId(), EventType.FILE_ADDED, response));
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.RESTORED,
                entity.getName(), actor.id(), actor.email(), null);
        return response;
    }

    @Transactional(rollbackFor = Exception.class)
    public void purgeNode(Long id) {
        var actor = userService.getMe();
        FileEntity entity = requireFileWithWriteAccess(id, actor.id());
        verifyRestrictedAppCanWriteIn(entity.getParentId());

        if (entity.getDeletedAt() == null) {
            throw new BusinessException("El archivo no está en la papelera");
        }

        List<FileEntity> subtree = collectSubtree(
                        entity, fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(entity.getWorkspaceId()))
                .stream()
                .sorted(Comparator.comparingInt((FileEntity e) -> Path.of(e.getLocation()).getNameCount()).reversed())
                .toList();

        for (FileEntity node : subtree) {
            try {
                storageAdapter.deleteIfExists(node.getLocation());
            } catch (IOException e) {
                throw new UncheckedIOException("No se pudo purgar: " + node.getLocation(), e);
            }
            thumbnailService.delete(node.getId());
            fileRepository.delete(node);
        }

        FileDTO purgedNode = FileDTO.builder().id(entity.getId().toString()).name(entity.getName()).build();
        eventPublisher.publishEvent(new FileTreeChangedEvent(entity.getWorkspaceId(), EventType.FILE_DELETED, purgedNode));
    }

    public List<FileDTO> listTrash(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        return toResponseNodes(fileRepository.findByWorkspaceIdAndDeletedAtIsNotNull(workspaceId));
    }

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
    @Transactional(rollbackFor = Exception.class)
    public void purgeExpiredTrash() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(TRASH_RETENTION_DAYS);
        List<FileEntity> expired = fileRepository.findByDeletedAtBefore(cutoff).stream()
                .sorted(Comparator.comparingInt((FileEntity e) -> Path.of(e.getLocation()).getNameCount()).reversed())
                .toList();

        if (expired.isEmpty()) {
            return;
        }
        log.info("Purgando {} elementos de la papelera con más de {} día(s)", expired.size(), TRASH_RETENTION_DAYS);

        for (FileEntity entity : expired) {
            try {
                storageAdapter.deleteIfExists(entity.getLocation());
            } catch (IOException e) {
                log.warn("No se pudo purgar '{}' del disco, se reintentará en el próximo ciclo", entity.getLocation(), e);
                continue;
            }
            thumbnailService.delete(entity.getId());
            fileRepository.delete(entity);
        }
    }

    private int activeUserShareCount(Long fileId) {
        LocalDateTime now = LocalDateTime.now();
        return (int) userFileShareRepository.findByFileId(fileId).stream()
                .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(now))
                .count();
    }

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
    @Transactional(rollbackFor = Exception.class)
    public void purgeExpiredUserShares() {
        List<UserFileShare> expired = userFileShareRepository.findByExpiresAtBefore(LocalDateTime.now());
        if (expired.isEmpty()) {
            return;
        }
        log.info("Purgando {} share(s) de usuario vencido(s)", expired.size());
        userFileShareRepository.deleteAll(expired);
    }

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
    @Transactional(rollbackFor = Exception.class)
    public void sendExpiringShareReminders() {
        LocalDateTime now = LocalDateTime.now();
        List<UserFileShare> expiringSoon = userFileShareRepository
                .findByExpiresAtBetweenAndExpiryReminderSentAtIsNull(now, now.plus(EXPIRING_SHARE_REMINDER_WINDOW));
        if (expiringSoon.isEmpty()) {
            return;
        }
        log.info("Avisando {} share(s) de usuario por vencer en las próximas 24hs", expiringSoon.size());
        for (UserFileShare share : expiringSoon) {
            fileRepository.findById(share.getFileId()).ifPresent(file ->
                    eventPublisher.publishEvent(new UserFileShareEvent(
                            share.getId(), file.getId(), file.getName(), share.getSharedWithEmail(), null,
                            share.getPermission(), share.getExpiresAt(), EventType.USER_FILE_SHARE_EXPIRING)));
            share.setExpiryReminderSentAt(now);
        }
        userFileShareRepository.saveAll(expiringSoon);
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO moveNode(Long id, Long newParentId) {
        var owner = userService.getMe();
        FileEntity entity = requireFileWithWriteAccess(id, owner.id());
        verifyRestrictedAppCanWriteIn(entity.getParentId());

        if (entity.getParentId() == null) {
            throw new BusinessException("No se puede mover la carpeta raíz");
        }

        if (Objects.equals(entity.getParentId(), newParentId)) {
            return toResponseNode(entity);
        }

        Map<Long, List<FileEntity>> childrenByParentId = childrenByParentId(entity.getWorkspaceId());

        FileEntity newParent = resolveParent(entity.getWorkspaceId(), newParentId, owner);
        verifyWriteAccess(newParent, owner.id());
        verifyRestrictedAppCanWriteIn(newParent.getId());

        if (newParent.getId().equals(entity.getId())
                || isDescendant(entity.getId(), newParent.getId(), childrenByParentId)) {
            throw new BusinessException("No se puede mover una carpeta dentro de sí misma o de una subcarpeta suya");
        }

        Path oldLocation = Path.of(entity.getLocation());
        Path newLocation = validateWithinBasePath(Path.of(newParent.getLocation()).resolve(entity.getName()));

        if (storageAdapter.exists(newLocation.toString())) {
            throw new BusinessException(
                    "Ya existe un archivo con el nombre '" + entity.getName() + "' en ese destino");
        }

        try {
            storageAdapter.move(oldLocation.toString(), newLocation.toString());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo mover: " + oldLocation, e);
        }

        LocalDateTime now = LocalDateTime.now();
        entity.setParentId(newParent.getId());
        entity.setLocation(newLocation.toString());
        entity.setUpdatedAt(now);

        if (entity.getType() == FileType.FOLDER) {
            relocateDescendants(entity, oldLocation, newLocation, now);
        }

        fileRepository.save(entity);

        FileDTO response = toResponseNode(entity);
        eventPublisher.publishEvent(new FileTreeChangedEvent(entity.getWorkspaceId(), EventType.FILE_UPDATED, response));
        fileActivityLogService.record(entity.getId(), entity.getWorkspaceId(), FileActivityAction.MOVED,
                entity.getName(), owner.id(), owner.email(), "a '" + newParent.getName() + "'");
        return response;
    }

    private boolean isDescendant(Long ancestorId, Long candidateId, Map<Long, List<FileEntity>> childrenByParentId) {
        for (FileEntity child : childrenByParentId.getOrDefault(ancestorId, List.of())) {
            if (child.getId().equals(candidateId) || isDescendant(child.getId(), candidateId, childrenByParentId)) {
                return true;
            }
        }
        return false;
    }

    private void relocateDescendants(FileEntity folder, Path oldLocation, Path newLocation, LocalDateTime now) {
        Map<Long, List<FileEntity>> childrenByParentId = childrenByParentId(folder.getWorkspaceId());

        List<FileEntity> descendants = new ArrayList<>();
        collectDescendants(folder.getId(), childrenByParentId, descendants);

        for (FileEntity descendant : descendants) {
            Path relative = oldLocation.relativize(Path.of(descendant.getLocation()));
            descendant.setLocation(newLocation.resolve(relative).toString());
            descendant.setUpdatedAt(now);
        }
        fileRepository.saveAll(descendants);
    }

    private void collectDescendants(Long parentId, Map<Long, List<FileEntity>> childrenByParentId, List<FileEntity> acc) {
        for (FileEntity child : childrenByParentId.getOrDefault(parentId, List.of())) {
            acc.add(child);
            collectDescendants(child.getId(), childrenByParentId, acc);
        }
    }

    private Map<Long, List<FileEntity>> childrenByParentId(Long workspaceId) {
        return fileRepository.findByWorkspaceIdAndDeletedAtIsNull(workspaceId).stream()
                .filter(f -> f.getParentId() != null)
                .collect(Collectors.groupingBy(FileEntity::getParentId));
    }

    private static Map<Long, List<FileEntity>> groupByParentId(List<FileEntity> files) {
        return files.stream()
                .filter(f -> f.getParentId() != null)
                .collect(Collectors.groupingBy(FileEntity::getParentId));
    }

    private List<FileEntity> collectSubtree(FileEntity root, List<FileEntity> pool) {
        Map<Long, List<FileEntity>> childrenByParentId = groupByParentId(pool);
        List<FileEntity> subtree = new ArrayList<>();
        subtree.add(root);
        collectDescendants(root.getId(), childrenByParentId, subtree);
        return subtree;
    }

    private FileDTO toResponseNode(FileEntity entity) {
        return toResponseNode(entity, activeUserShareCount(entity.getId()));
    }

    private FileDTO toResponseNode(FileEntity entity, int sharedWithUserCount) {
        return FileDTO.builder()
                .id(entity.getId().toString())
                .name(entity.getName())
                .metadata(FileDTO.Metadata.builder()
                        .type(entity.getType())
                        .size(entity.getSize())
                        .lastModified(entity.getUpdatedAt())
                        .createdAt(entity.getCreatedAt())
                        .contentType(entity.getContentType())
                        .checksum(entity.getChecksum())
                        .favorite(entity.isFavorite())
                        .lastAccessedAt(entity.getLastAccessedAt())
                        .folderColor(entity.getFolderColor())
                        .folderIcon(entity.getFolderIcon())
                        .expiresOn(entity.getExpiresOn())
                        .sharedWithUserCount(sharedWithUserCount)
                        .build())
                .build();
    }

    private List<FileDTO> toResponseNodes(List<FileEntity> entities) {
        List<Long> fileIds = entities.stream().map(FileEntity::getId).toList();
        LocalDateTime activeCutoff = LocalDateTime.now();
        Map<Long, Long> sharedWithUserCountByFileId = userFileShareRepository.findByFileIdIn(fileIds).stream()
                .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(activeCutoff))
                .collect(Collectors.groupingBy(UserFileShare::getFileId, Collectors.counting()));

        return entities.stream()
                .map(entity -> toResponseNode(entity,
                        sharedWithUserCountByFileId.getOrDefault(entity.getId(), 0L).intValue()))
                .toList();
    }

    public List<FileSearchResult> searchFiles(Long workspaceId, String query) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        if (query == null || query.isBlank()) {
            return List.of();
        }

        String trimmed = query.trim();
        List<FileEntity> matches = fileRepository.searchByWorkspaceIdAndQuery(
                workspaceId, trimmed, toFullTextTerms(trimmed));
        Map<Long, FileEntity> byId = loadAncestors(matches);

        return matches.stream()
                .map(match -> FileSearchResult.builder()
                        .id(match.getId().toString())
                        .name(match.getName())
                        .type(match.getType())
                        .parentId(match.getParentId() != null ? match.getParentId().toString() : null)
                        .path(buildBreadcrumb(match, byId))
                        .build())
                .toList();
    }

    private static String toFullTextTerms(String query) {
        return Arrays.stream(query.split("[^\\p{L}\\p{M}\\p{N}_]+"))
                .filter(term -> term.length() >= FULLTEXT_MIN_TERM_LENGTH)
                .filter(term -> !FULLTEXT_STOPWORDS.contains(term.toLowerCase(Locale.ROOT)))
                .map(term -> "+" + term + "*")
                .collect(Collectors.joining(" "));
    }

    private Map<Long, FileEntity> loadAncestors(List<FileEntity> nodes) {
        Map<Long, FileEntity> byId = new HashMap<>();
        Set<Long> pendingIds = nodes.stream()
                .map(FileEntity::getParentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        while (!pendingIds.isEmpty()) {
            List<FileEntity> fetched = fileRepository.findAllById(pendingIds);
            fetched.forEach(f -> byId.put(f.getId(), f));

            pendingIds = fetched.stream()
                    .map(FileEntity::getParentId)
                    .filter(Objects::nonNull)
                    .filter(id -> !byId.containsKey(id))
                    .collect(Collectors.toSet());
        }

        return byId;
    }

    private List<String> buildBreadcrumb(FileEntity node, Map<Long, FileEntity> byId) {
        List<String> ancestors = new ArrayList<>();
        Long parentId = node.getParentId();
        while (parentId != null) {
            FileEntity parent = byId.get(parentId);
            if (parent == null) {
                break;
            }
            ancestors.add(parent.getName());
            parentId = parent.getParentId();
        }
        Collections.reverse(ancestors);
        return ancestors;
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO setFavorite(Long id, boolean favorite) {
        FileEntity entity = requireFileWithWriteAccess(id, userService.getMe().id());

        entity.setFavorite(favorite);
        entity.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(entity);

        return toResponseNode(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO setExpiration(Long id, LocalDate expiresOn) {
        FileEntity entity = requireFileWithWriteAccess(id, userService.getMe().id());
        if (entity.getType() != FileType.FILE) {
            throw new BusinessException("Solo los archivos tienen vencimiento");
        }

        entity.setExpiresOn(expiresOn);
        entity.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(entity);

        return toResponseNode(entity);
    }

    /** Files already expired or expiring within the window, soonest first. */
    public List<FileDTO> listExpiring(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        return toResponseNodes(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndExpiresOnLessThanEqualOrderByExpiresOn(
                workspaceId, LocalDate.now().plusDays(EXPIRING_WINDOW_DAYS)));
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO setFolderCustomization(Long id, String color, String icon) {
        FileEntity entity = requireFileWithWriteAccess(id, userService.getMe().id());

        if (entity.getType() != FileType.FOLDER) {
            throw new BusinessException("Solo se puede personalizar color/ícono de una carpeta");
        }

        entity.setFolderColor(color);
        entity.setFolderIcon(icon);
        entity.setUpdatedAt(LocalDateTime.now());
        fileRepository.save(entity);

        return toResponseNode(entity);
    }

    public List<FileDTO> listFavorites(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        return toResponseNodes(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(workspaceId));
    }

    public List<FileDTO> listRecent(Long workspaceId, Integer limit) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        Pageable pageable = PageRequest.of(0, limit != null && limit > 0 ? limit : DEFAULT_RECENT_LIMIT);
        return toResponseNodes(fileRepository
                .findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(workspaceId, pageable));
    }

    public List<FileDTO> listSharedWithMe() {
        Long userId = userService.getMe().id();
        List<UserFileShare> activeShares = userFileShareRepository.findActiveBySharedWithUserId(userId, LocalDateTime.now());

        return activeShares.stream()
                .map(share -> fileRepository.findById(share.getFileId()).orElse(null))
                .filter(Objects::nonNull)
                .map(this::toResponseNode)
                .toList();
    }

    public List<FileActivityResponse> getActivity(Long id) {
        requireFileWithReadAccess(id, userService.getMe().id());

        return fileActivityRepository.findByFileIdOrderByCreatedAtDesc(id).stream()
                .map(fileActivityMapper::toResponse)
                .toList();
    }

    private Path validateWithinBasePath(Path path) {
        Path basePath = Path.of(storageProperties.basePath()).normalize().toAbsolutePath();
        Path normalized = path.normalize().toAbsolutePath();

        if (!normalized.startsWith(basePath)) {
            throw new ServiceException("La ubicación está fuera del directorio permitido");
        }

        return normalized;
    }

    private void verifyRestrictedAppCanWriteIn(Long folderId) {
        if (sourceAppResolver.resolveCallingApp().filter(RESTRICTED_WRITER_APP::equals).isEmpty()) {
            return;
        }
        Long restrictedApiId = apiRegistry.idOf(RESTRICTED_WRITER_APP).orElse(null);
        Long currentId = restrictedApiId == null ? null : folderId;
        while (currentId != null) {
            if (appFileShareRepository.findByFileIdAndApiId(currentId, restrictedApiId)
                    .map(AppFileShare::getPermission)
                    .filter(WRITE_GRANTING_PERMISSIONS::contains)
                    .isPresent()) {
                return;
            }
            currentId = fileRepository.findById(currentId).map(FileEntity::getParentId).orElse(null);
        }
        throw new PermissionDeniedException("Eva solo puede escribir en las carpetas compartidas con ella");
    }

    private FileEntity resolveParent(Long workspaceId, Long parentId, UserMe owner) {
        if (parentId == null) {
            return getOrCreateRoot(workspaceId, owner);
        }

        FileEntity parent = fileRepository.findById(parentId)
                .orElseThrow(() -> new EntityNotFoundException("No se encontró la carpeta con id " + parentId));

        if (parent.getType() != FileType.FOLDER) {
            throw new BusinessException("El destino no es una carpeta");
        }

        if (!parent.getWorkspaceId().equals(workspaceId)) {
            throw new PermissionDeniedException("No tiene permisos sobre esta carpeta");
        }

        return parent;
    }
}
