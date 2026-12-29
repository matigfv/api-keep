package api.m2.file.service;

import api.m2.file.clients.identity.IdentityClient;
import api.m2.file.clients.identity.requests.CreateApiKeyRequest;
import api.m2.file.clients.identity.response.ApiKeyDTO;
import api.m2.file.entity.ConnectionShare;
import api.m2.file.entity.FileEntity;
import api.m2.file.enums.FileType;
import api.m2.file.enums.SharePermission;
import api.m2.file.exceptions.BusinessException;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.record.connections.ConnectionFolder;
import api.m2.file.record.connections.ConnectionResponse;
import api.m2.file.record.connections.CreateConnectionRequest;
import api.m2.file.record.connections.CreatedConnectionResponse;
import api.m2.file.record.connections.ShareWithConnectionRequest;
import api.m2.file.repository.ConnectionShareRepository;
import api.m2.file.repository.FileRepository;
import api.m2.file.service.workspace.WorkspaceService;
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
                .map(key -> new ConnectionResponse(key.id(), key.name(), key.prefix(), foldersOf(key.id())))
                .toList();
    }

    public CreatedConnectionResponse create(CreateConnectionRequest request) {
        verifyMember(request.workspaceId());
        var created = identityClient.createApiKey(
                new CreateApiKeyRequest(request.workspaceId(), APP_NAME, request.name()));
        return new CreatedConnectionResponse(created.details().id(), created.details().name(), created.key());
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
                        .map(folder -> new ConnectionFolder(folder.getId(), folder.getName(), share.getPermission()))
                        .stream())
                .toList();
    }
}
