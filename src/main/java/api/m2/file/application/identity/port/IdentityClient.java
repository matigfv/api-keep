package api.m2.file.application.identity.port;

import api.m2.file.dto.identity.AcceptRejectInvitationDTO;
import api.m2.file.dto.identity.AddWorkspaceRecord;
import api.m2.file.dto.identity.CreateApiKeyRequest;
import api.m2.file.dto.identity.IntrospectRequest;
import api.m2.file.dto.identity.ApiKeyDTO;
import api.m2.file.dto.identity.ApiKeyIdentity;
import api.m2.file.dto.identity.CreatedApiKey;
import api.m2.file.dto.identity.OnboardingStartRequest;
import api.m2.file.dto.identity.SetDefaultWorkspaceRequest;
import api.m2.file.dto.identity.UserToAdd;
import api.m2.file.dto.identity.WorkspaceSendInvitationDTO;
import api.m2.file.dto.identity.OnboardingStartResponse;
import api.m2.file.dto.identity.UserLookupResponse;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.dto.identity.WorkspaceAdded;
import api.m2.file.dto.identity.WorkspaceInvitationDTO;
import api.m2.file.dto.identity.WorkspaceSentInvitationDTO;
import api.m2.file.dto.identity.WorkspaceMemberDTO;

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
