package api.m2.file.application.files;

import org.apache.commons.lang3.StringUtils;
import api.m2.file.application.identity.UserService;
import api.m2.file.application.identity.WorkspaceService;
import api.m2.file.domain.files.FileActivityRepository;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.domain.sharing.UserFileShareRepository;
import api.m2.file.dto.files.FileActivityResponse;
import api.m2.file.dto.files.FileDTO;
import api.m2.file.dto.files.FileSearchResult;
import api.m2.file.dto.files.WorkspaceUsageResponse;
import api.m2.file.shared.config.properties.StorageProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FileBrowseService {

    private static final int DEFAULT_RECENT_LIMIT = 20;
    private static final int EXPIRING_WINDOW_DAYS = 60;
    private static final int FULLTEXT_MIN_TERM_LENGTH = 3;
    private static final Set<String> FULLTEXT_STOPWORDS = Set.of("about", "are", "com", "for", "from", "how",
            "that", "the", "this", "was", "what", "when", "where", "who", "will", "with", "und", "www");

    private final FileRepository fileRepository;
    private final UserFileShareRepository userFileShareRepository;
    private final StorageProperties storageProperties;
    private final FileDTOMapper fileDTOMapper;
    private final UserService userService;
    private final WorkspaceService workspaceService;
    private final FileActivityRepository fileActivityRepository;
    private final FileActivityMapper fileActivityMapper;
    private final FileAccess fileAccess;
    private final FileTree fileTree;
    private final FileResponses fileResponses;

    public FileDTO getPersonalFolder(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        FileEntity root = fileTree.getOrCreateRoot(workspaceId, owner);

        List<FileEntity> files = fileRepository.findByWorkspaceIdAndDeletedAtIsNull(workspaceId);

        var childrenByParentId = files.stream()
                .filter(file -> file.getParentId() != null)
                .collect(Collectors.groupingBy(FileEntity::getParentId));

        List<Long> allFileIds = files.stream().map(FileEntity::getId).toList();

        LocalDateTime activeCutoff = LocalDateTime.now();
        var sharedWithUserCountByFileId = userFileShareRepository.findByFileIdIn(allFileIds)
                .stream()
                .filter(share -> share.getExpiresAt() == null || share.getExpiresAt().isAfter(activeCutoff))
                .collect(Collectors.groupingBy(UserFileShare::getFileId, Collectors.counting()));

        return fileDTOMapper.toFileDTO(root, childrenByParentId, sharedWithUserCountByFileId);
    }

    public FileDTO getSubtree(Long id) {
        FileEntity root = FileAccess.requireNotTrashed(fileAccess.requireWithReadAccess(id, userService.getMe().id()));

        return subtreeOf(root);
    }

    public FileDTO subtreeOf(FileEntity root) {
        return fileDTOMapper.toFileDTO(root, fileTree.childrenByParentId(root.getWorkspaceId()), Map.of());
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

    public List<FileSearchResult> searchFiles(Long workspaceId, String query) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        if (StringUtils.isBlank(query)) {
            return List.of();
        }

        String trimmed = StringUtils.trim(query);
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
                .filter(term -> !FULLTEXT_STOPWORDS.contains(StringUtils.toRootLowerCase(term)))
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

    /** Files already expired or expiring within the window, soonest first. */
    public List<FileDTO> listExpiring(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        return fileResponses.toResponseNodes(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndExpiresOnLessThanEqualOrderByExpiresOn(
                workspaceId, LocalDate.now().plusDays(EXPIRING_WINDOW_DAYS)));
    }

    public List<FileDTO> listFavorites(Long workspaceId) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        return fileResponses.toResponseNodes(fileRepository.findByWorkspaceIdAndDeletedAtIsNullAndFavoriteTrue(workspaceId));
    }

    public List<FileDTO> listRecent(Long workspaceId, Integer limit) {
        var owner = userService.getMe();
        workspaceService.verifyUserIsMemberOfWorkspace(workspaceId, owner.id());

        int size = limit != null && limit > 0 ? limit : DEFAULT_RECENT_LIMIT;
        return fileResponses.toResponseNodes(fileRepository
                .findByWorkspaceIdAndDeletedAtIsNullAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(workspaceId, size));
    }

    public List<FileDTO> listSharedWithMe() {
        Long userId = userService.getMe().id();
        List<UserFileShare> activeShares = userFileShareRepository.findActiveBySharedWithUserId(userId, LocalDateTime.now());

        return activeShares.stream()
                .map(share -> fileRepository.findById(share.getFileId()).orElse(null))
                .filter(file -> file != null && file.getDeletedAt() == null)
                .map(fileResponses::toResponseNode)
                .toList();
    }

    public List<FileActivityResponse> getActivity(Long id) {
        FileAccess.requireNotTrashed(fileAccess.requireWithReadAccess(id, userService.getMe().id()));

        return fileActivityRepository.findByFileIdOrderByCreatedAtDesc(id).stream()
                .map(fileActivityMapper::toResponse)
                .toList();
    }
}
