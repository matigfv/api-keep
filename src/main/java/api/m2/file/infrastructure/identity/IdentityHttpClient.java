package api.m2.file.infrastructure.identity;

import api.m2.file.application.identity.port.IdentityClient;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PatchExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

import java.util.List;

@HttpExchange
public interface IdentityHttpClient extends IdentityClient {

    @Override
    @PostExchange("/v1/users")
    UserMe createLogInUser(@RequestBody UserToAdd user);

    @Override
    @PostExchange("/v1/onboarding/start")
    OnboardingStartResponse startOnboarding(@RequestBody OnboardingStartRequest request);

    @Override
    @PatchExchange("/v1/onboarding/{userId}/first-login")
    void changeUserFirstLoginStatus(@PathVariable Long userId);


    @Override
    @PostExchange("/v1/api-keys")
    CreatedApiKey createApiKey(@RequestBody CreateApiKeyRequest request);

    @Override
    @GetExchange("/v1/api-keys")
    List<ApiKeyDTO> getApiKeys(@RequestParam Long workspaceId, @RequestParam String app);

    @Override
    @DeleteExchange("/v1/api-keys/{id}")
    void revokeApiKey(@PathVariable Long id);

    @Override
    @PostExchange("/v1/api-keys/introspect")
    ApiKeyIdentity introspect(@RequestBody IntrospectRequest request);

    @Override
    @GetExchange("/v1/users/me")
    UserMe getMe();

    @Override
    @GetExchange("/v1/users/lookup")
    UserLookupResponse lookupUser(@RequestParam String email);

    @Override
    @PostExchange("/v1/workspaces")
    List<WorkspaceAdded> createWorkspaces(@RequestBody List<AddWorkspaceRecord> workspaces);

    @Override
    @PutExchange("/v1/workspaces/default")
    void setDefaultWorkspace(@RequestBody SetDefaultWorkspaceRequest request);

    @Override
    @GetExchange("/v1/workspaces/members")
    List<WorkspaceMemberDTO> getWorkspaces();

    @Override
    @GetExchange("/v1/invitations")
    List<WorkspaceInvitationDTO> getInvitations();

    @Override
    @GetExchange("/v1/workspaces/{workspaceId}/members/{userId}")
    void verifyMembership(@PathVariable Long workspaceId, @PathVariable Long userId);

    @Override
    @DeleteExchange("/v1/workspaces/{workspaceId}")
    void leaveWorkspace(@PathVariable Long workspaceId);

    @Override
    @DeleteExchange("/v1/workspaces/{workspaceId}/members/{userId}")
    void removeMember(@PathVariable Long workspaceId, @PathVariable Long userId);

    @Override
    @PutExchange("/v1/onboarding/tour")
    void markTourAsSeen();

    @Override
    @PostExchange("/v1/invitations/{workspaceId}")
    void sendInvitation(@PathVariable Long workspaceId, @RequestBody WorkspaceSendInvitationDTO body);

    @Override
    @PatchExchange("/v1/invitations")
    void acceptRejectInvitation(@RequestBody AcceptRejectInvitationDTO body);

    @Override
    @GetExchange("/v1/invitations/sent")
    List<WorkspaceSentInvitationDTO> getSentInvitations();

    @Override
    @DeleteExchange("/v1/invitations/{invitationId}")
    void cancelInvitation(@PathVariable Long invitationId);

}
