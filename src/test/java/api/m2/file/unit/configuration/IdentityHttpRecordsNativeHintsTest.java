package api.m2.file.unit.configuration;

import api.m2.file.clients.identity.requests.SetDefaultWorkspaceRequest;
import api.m2.file.configuration.WebBindingRuntimeHints;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Records used only as an HTTP body towards api-identity are never touched by Spring MVC binding,
 * so the native image would not keep their reflection metadata. A missing registration fails only
 * in prod (closed-world reflection), never in JVM tests — so we pin it here.
 */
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
