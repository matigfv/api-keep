package api.keep.application.connections;

import org.apache.commons.lang3.StringUtils;
import api.keep.application.files.FileBrowseService;
import api.keep.application.files.FileDownloadService;
import api.keep.application.files.FileUploadService;
import api.keep.application.identity.port.IdentityClient;
import api.keep.dto.identity.IntrospectRequest;
import api.keep.dto.identity.ApiKeyIdentity;
import api.keep.domain.connections.ConnectionShare;
import api.keep.domain.files.FileEntity;
import api.keep.domain.files.FileType;
import api.keep.domain.sharing.SharePermission;
import api.keep.shared.exception.BusinessException;
import api.keep.shared.exception.EntityAlreadyExistsException;
import api.keep.shared.exception.EntityNotFoundException;
import api.keep.shared.exception.PermissionDeniedException;
import api.keep.dto.files.DownloadableFile;
import api.keep.dto.files.FileDTO;
import api.keep.dto.files.UploadedFile;
import api.keep.dto.connections.ConnectionFolder;
import api.keep.domain.connections.ConnectionShareRepository;
import api.keep.domain.files.FileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/** What another system sees with its API key: the folders shared with that connection and nothing else. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConnectedService {

    private final IdentityClient identityClient;
    private final ConnectionShareRepository shareRepository;
    private final FileRepository fileRepository;
    private final FileBrowseService fileBrowseService;
    private final FileDownloadService fileDownloadService;
    private final FileUploadService fileUploadService;

    public List<ConnectionFolder> folders(String key) {
        var connection = authenticate(key);
        return shareRepository.findByConnectionId(connection.id()).stream()
                .flatMap(share -> fileRepository.findById(share.getFileId())
                        .filter(folder -> folder.getDeletedAt() == null
                                && folder.getWorkspaceId().equals(connection.workspaceId()))
                        .map(folder -> ConnectionFolder.builder()
                                .folderId(folder.getId())
                                .name(folder.getName())
                                .permission(share.getPermission())
                                .build())
                        .stream())
                .toList();
    }

    public FileDTO subtree(String key, Long folderId) {
        return fileBrowseService.subtreeOf(requireShared(authenticate(key), folderId, false));
    }

    public DownloadableFile download(String key, Long fileId) {
        var node = requireShared(authenticate(key), fileId, false);
        try {
            return fileDownloadService.download(node);
        } catch (EntityNotFoundException missing) {
            // the original message carries the server path
            log.warn("Falta en disco el archivo {}", fileId, missing);
            throw new EntityNotFoundException("El archivo " + fileId + " no está disponible");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public FileDTO upload(String key, Long folderId, UploadedFile file) {
        var connection = authenticate(key);
        var folder = requireShared(connection, folderId, true);
        if (folder.getType() != FileType.FOLDER) {
            throw new BusinessException("El destino no es una carpeta");
        }
        try {
            return fileUploadService.storeUpload(folder, connection.createdBy(), connection.name(), file);
        } catch (EntityAlreadyExistsException duplicate) {
            // the original message names a file the connection may not be allowed to see
            throw new EntityAlreadyExistsException("Ese contenido ya existe en el workspace");
        }
    }

    private ApiKeyIdentity authenticate(String key) {
        if (StringUtils.isBlank(key)) {
            throw new BadCredentialsException("Falta la API key");
        }
        try {
            var connection = identityClient.introspect(IntrospectRequest.builder()
                    .key(key)
                    .build());
            if (!ConnectionService.APP_NAME.equals(connection.app())) {
                throw new BadCredentialsException("La API key no es para esta aplicación");
            }
            return connection;
        } catch (EntityNotFoundException unknownKey) {
            throw new BadCredentialsException("API key inválida o revocada");
        }
    }

    /** The share can be on the node itself or on any folder above it. Anything else looks like it does not exist. */
    private FileEntity requireShared(ApiKeyIdentity connection, Long id, boolean write) {
        var notFound = new EntityNotFoundException("No se encontró el archivo con id " + id);
        FileEntity node = fileRepository.findById(id).orElseThrow(() -> notFound);

        var permissions = new ArrayList<SharePermission>();
        for (FileEntity current = node; current != null;
                current = current.getParentId() == null
                        ? null : fileRepository.findById(current.getParentId()).orElse(null)) {
            if (current.getDeletedAt() != null || !current.getWorkspaceId().equals(connection.workspaceId())) {
                throw notFound;
            }
            shareRepository.findByConnectionIdAndFileId(connection.id(), current.getId())
                    .map(ConnectionShare::getPermission)
                    .ifPresent(permissions::add);
        }

        if (permissions.isEmpty()) {
            throw notFound;
        }
        if (write && !permissions.contains(SharePermission.READ_WRITE)) {
            throw new PermissionDeniedException("Esta conexión solo puede leer esa carpeta");
        }
        return node;
    }
}
