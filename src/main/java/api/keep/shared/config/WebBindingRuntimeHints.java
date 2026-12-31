package api.keep.shared.config;

import api.keep.dto.identity.SetDefaultWorkspaceRequest;
import api.keep.dto.identity.WorkspaceInvitationDTO;
import api.keep.event.identity.InvitationAcceptedReceivedEvent;
import api.keep.event.identity.InvitationReceivedEvent;
import api.keep.event.identity.MemberRemovedReceivedEvent;
import api.keep.dto.files.FileDTO;
import api.keep.shared.websocket.EventWrapper;
import api.keep.event.sharing.UserFileShareEvent;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;

public class WebBindingRuntimeHints implements RuntimeHintsRegistrar {

    private static final Class<?>[] RECORD_TYPES = {
            EventWrapper.class,
            FileDTO.class,
            FileDTO.Metadata.class,
            WorkspaceInvitationDTO.class,
            InvitationReceivedEvent.class,
            InvitationAcceptedReceivedEvent.class,
            MemberRemovedReceivedEvent.class,
            UserFileShareEvent.class,
            SetDefaultWorkspaceRequest.class,
    };

    @Override
    public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
        for (Class<?> type : RECORD_TYPES) {
            hints.reflection().registerType(type, MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                    MemberCategory.INVOKE_DECLARED_METHODS);
        }
    }
}
