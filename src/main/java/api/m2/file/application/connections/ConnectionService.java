package api.m2.file.application.connections;

import api.m2.file.application.identity.UserService;
import api.m2.file.application.identity.port.IdentityClient;
import api.m2.file.dto.identity.CreateApiKeyRequest;
import api.m2.file.dto.identity.ApiKeyDTO;
import api.m2.file.domain.connections.ConnectionShare;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileType;
import api.m2.file.domain.sharing.SharePermission;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.dto.connections.ConnectionFolder;
import api.m2.file.dto.connections.ConnectionResponse;
import api.m2.file.dto.connections.CreateConnectionRequest;
import api.m2.file.dto.connections.CreatedConnectionResponse;
import api.m2.file.dto.connections.ShareWithConnectionRequest;
import api.m2.file.domain.connections.ConnectionShareRepository;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.application.identity.WorkspaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Management side of the connections: the keys live in api-identity, what each one can see lives here. */
@Service
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ConnectionService {

    public static final String APP_NAME = "api-keep";

    private final IdentityClient identityClient;
    private final ConnectionShareRepository shareRepository;
    private final FileRepository fileRepository;
    private final UserService userService;
    private final WorkspaceService workspaceService;

    public List<ConnectionResponse> list(Long workspaceId) {
        verifyMember(workspaceId);
        return keysOf(workspaceId).stream()
                .map(key -> ConnectionResponse.builder()
                        .id(key.id())
                        .name(key.name())
                        .prefix(key.prefix())
                        .folders(foldersOf(key.id()))
                        .build())
                .toList();
    }

    public CreatedConnectionResponse create(CreateConnectionRequest request) {
        verifyMember(request.workspaceId());
        var created = identityClient.createApiKey(
                CreateApiKeyRequest.builder()
                        .workspaceId(request.workspaceId())
                        .app(APP_NAME)
                        .name(request.name())
                        .build());
        return CreatedConnectionResponse.builder()
                .id(created.details().id())
                .name(created.details().name())
                .key(created.key())
                .build();
    }

    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long connectionId, Long workspaceId) {
        verifyConnection(connectionId, workspaceId);
        shareRepository.deleteByConnectionId(connectionId);
        identityClient.revokeApiKey(connectionId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void share(Long connectionId, ShareWithConnectionRequest request) {
        var userId = verifyConnection(connectionId, request.workspaceId());
        if (request.permission() == SharePermission.WRITE) {
            throw new BusinessException("El permiso debe ser de lectura o de lectura y escritura");
        }

        FileEntity folder = fileRepository.findById(request.folderId())
                .filter(file -> file.getType() == FileType.FOLDER && file.getDeletedAt() == null
                        && file.getWorkspaceId().equals(request.workspaceId()))
                .orElseThrow(() -> new EntityNotFoundException("No se encontró la carpeta " + request.folderId()));

        var share = shareRepository.findByConnectionIdAndFileId(connectionId, folder.getId())
                .orElseGet(() -> ConnectionShare.builder()
                        .connectionId(connectionId)
                        .fileId(folder.getId())
                        .createdBy(userId)
                        .build());
        share.setPermission(request.permission());
        shareRepository.save(share);
    }

    @Transactional(rollbackFor = Exception.class)
    public void unshare(Long connectionId, Long workspaceId, Long folderId) {
        verifyConnection(connectionId, workspaceId);
        shareRepository.findByConnectionIdAndFileId(connectionId, folderId).ifPresent(shareRepository::delete);
    }

    private Long verifyMember(Long workspaceId) {
        var userId = userService.getMe().id();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, userId);
        return userId;
    }

    private Long verifyConnection(Long connectionId, Long workspaceId) {
        var userId = verifyMember(workspaceId);
        if (keysOf(workspaceId).stream().noneMatch(key -> key.id().equals(connectionId))) {
            throw new EntityNotFoundException("No se encontró la conexión " + connectionId);
        }
        return userId;
    }

    private List<ApiKeyDTO> keysOf(Long workspaceId) {
        return identityClient.getApiKeys(workspaceId, APP_NAME);
    }

    private List<ConnectionFolder> foldersOf(Long connectionId) {
        return shareRepository.findByConnectionId(connectionId).stream()
                .flatMap(share -> fileRepository.findById(share.getFileId())
                        .filter(folder -> folder.getDeletedAt() == null)
                        .map(folder -> ConnectionFolder.builder()
                                .folderId(folder.getId())
                                .name(folder.getName())
                                .permission(share.getPermission())
                                .build())
                        .stream())
                .toList();
    }
}
