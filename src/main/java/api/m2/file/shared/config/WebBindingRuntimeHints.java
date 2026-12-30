package api.m2.file.shared.config;

import api.m2.file.dto.identity.SetDefaultWorkspaceRequest;
import api.m2.file.dto.identity.WorkspaceInvitationDTO;
import api.m2.file.event.identity.InvitationAcceptedReceivedEvent;
import api.m2.file.event.identity.InvitationReceivedEvent;
import api.m2.file.event.identity.MemberRemovedReceivedEvent;
import api.m2.file.dto.files.FileDTO;
import api.m2.file.shared.websocket.EventWrapper;
import api.m2.file.event.sharing.UserFileShareEvent;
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
