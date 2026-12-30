package api.m2.file.shared.websocket;

public final class WebSocketTopics {

    public static final String FILES = "/topic/files";
    public static final String WORKSPACES = "/topic/workspace";
    public static final String INVITATIONS = "/topic/invitations";
    public static final String MEMBERSHIP = "/topic/membership";
    public static final String USER_SHARES = "/topic/shares/users";

    private static final String NEW = "/new";
    private static final String UPDATE = "/update";
    private static final String DELETE = "/delete";
    private static final String REMOVE = "/remove";

    private WebSocketTopics() {
    }

    public static String filesNew(Long workspaceId) {
        return FILES + "/" + workspaceId + NEW;
    }

    public static String filesUpdate(Long workspaceId) {
        return FILES + "/" + workspaceId + UPDATE;
    }

    public static String filesDelete(Long workspaceId) {
        return FILES + "/" + workspaceId + DELETE;
    }

    public static String workspaceMembersUpdate(Long workspaceId) {
        return WORKSPACES + "/" + workspaceId + "/members" + UPDATE;
    }

    public static String invitationsNew(String invitedUserEmail) {
        return INVITATIONS + "/" + invitedUserEmail + NEW;
    }

    public static String membershipRemoved(String removedUserEmail) {
        return MEMBERSHIP + "/" + removedUserEmail + REMOVE;
    }

    public static String userSharesNew(String recipientEmail) {
        return USER_SHARES + "/" + recipientEmail + NEW;
    }
}
