package api.m2.file.unit.security;

import api.m2.file.dto.identity.TokenSettings;
import api.m2.file.shared.config.properties.JwtConverterProperties;
import api.m2.file.shared.security.JwtAuthenticationConverter;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationConverterTest {

    private JwtAuthenticationConverter converter = converter("realm_access.roles");

    @Test
    void readsKeycloakRealmRolesByDefault() {
        var jwt = jwt("realm_access", Map.of("roles", List.of("ROLE_ADMIN", "offline_access")));

        assertThat(roles(jwt)).containsExactly("ROLE_ADMIN");
    }

    @Test
    void readsRolesFromTheConfiguredTopLevelClaimEvenWithDotsInItsName() {
        converter = converter("https://example.com/roles");

        assertThat(roles(jwt("https://example.com/roles", List.of("ROLE_FAMILY")))).containsExactly("ROLE_FAMILY");
    }

    @Test
    void grantsNoRolesWhenTheClaimIsMissingOrNotAList() {
        assertThat(roles(jwt("realm_access", "ROLE_ADMIN"))).isEmpty();
        assertThat(roles(jwt("other", "x"))).isEmpty();
    }

    @Test
    void ignoresATopLevelClaimThatOnlyLooksLikeTheNestedPath() {
        assertThat(roles(jwt("realm_access.roles", List.of("ROLE_ADMIN")))).isEmpty();
    }

    private static JwtAuthenticationConverter converter(String rolesClaim) {
        var provider = org.mockito.Mockito.mock(api.m2.file.shared.security.OidcSettingsProvider.class);
        var settings = TokenSettings.builder()
                .issuerUrl("")
                .jwksUrl("")
                .rolesClaim(rolesClaim)
                .build();
        org.mockito.Mockito.when(provider.tokenSettings()).thenReturn(settings);
        return new JwtAuthenticationConverter(JwtConverterProperties.builder()
                .principleAttribute("email")
                .build(), provider);
    }

    private List<String> roles(Jwt jwt) {
        return converter.convert(jwt).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .toList();
    }

    private Jwt jwt(String claim, Object value) {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject("s").claim(claim, value).build();
    }
}
