package api.m2.file.unit.configuration;

import api.m2.file.dto.identity.SetDefaultWorkspaceRequest;
import api.m2.file.shared.config.WebBindingRuntimeHints;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

import static org.assertj.core.api.Assertions.assertThat;

class IdentityHttpRecordsNativeHintsTest {

    @Test
    void setDefaultWorkspaceRequest_isRegisteredForReflectionInTheNativeImage() {
        var hints = new RuntimeHints();

        new WebBindingRuntimeHints().registerHints(hints, getClass().getClassLoader());

        assertThat(RuntimeHintsPredicates.reflection()
                .onType(SetDefaultWorkspaceRequest.class)
                .withMemberCategories(MemberCategory.INVOKE_DECLARED_CONSTRUCTORS, MemberCategory.INVOKE_DECLARED_METHODS))
                .accepts(hints);
    }
}
