package api.keep.application.identity.port;

import api.keep.dto.identity.AcceptRejectInvitationDTO;
import api.keep.dto.identity.AddWorkspaceRecord;
import api.keep.dto.identity.CreateApiKeyRequest;
import api.keep.dto.identity.IntrospectRequest;
import api.keep.dto.identity.ApiKeyDTO;
import api.keep.dto.identity.ApiKeyIdentity;
import api.keep.dto.identity.CreatedApiKey;
import api.keep.dto.identity.OnboardingStartRequest;
import api.keep.dto.identity.SetDefaultWorkspaceRequest;
import api.keep.dto.identity.UserToAdd;
import api.keep.dto.identity.WorkspaceSendInvitationDTO;
import api.keep.dto.identity.OnboardingStartResponse;
import api.keep.dto.identity.UserLookupResponse;
import api.keep.dto.identity.UserMe;
import api.keep.dto.identity.WorkspaceAdded;
import api.keep.dto.identity.WorkspaceInvitationDTO;
import api.keep.dto.identity.WorkspaceSentInvitationDTO;
import api.keep.dto.identity.WorkspaceMemberDTO;

import java.util.List;

public interface IdentityClient {

    UserMe createLogInUser(UserToAdd user);

    OnboardingStartResponse startOnboarding(OnboardingStartRequest request);

    void changeUserFirstLoginStatus(Long userId);


    CreatedApiKey createApiKey(CreateApiKeyRequest request);

    List<ApiKeyDTO> getApiKeys(Long workspaceId, String app);

    void revokeApiKey(Long id);

    ApiKeyIdentity introspect(IntrospectRequest request);

    UserMe getMe();

    UserLookupResponse lookupUser(String email);

    List<WorkspaceAdded> createWorkspaces(List<AddWorkspaceRecord> workspaces);

    void setDefaultWorkspace(SetDefaultWorkspaceRequest request);

    List<WorkspaceMemberDTO> getWorkspaces();

    List<WorkspaceInvitationDTO> getInvitations();

    void verifyMembership(Long workspaceId, Long userId);

    void leaveWorkspace(Long workspaceId);

    void removeMember(Long workspaceId, Long userId);

    void markTourAsSeen();

    void sendInvitation(Long workspaceId, WorkspaceSendInvitationDTO body);

    void acceptRejectInvitation(AcceptRejectInvitationDTO body);

    List<WorkspaceSentInvitationDTO> getSentInvitations();

    void cancelInvitation(Long invitationId);

}
