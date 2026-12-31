package api.m2.file.shared.security;

import api.m2.file.dto.identity.OidcClientDTO;
import api.m2.file.dto.identity.OidcSettingsDTO;
import api.m2.file.shared.config.properties.JwtConverterProperties;
import api.m2.file.shared.config.properties.JwtProperties;
import api.m2.file.shared.config.properties.IdentityProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Component
@Slf4j
@RegisterReflectionForBinding({OidcSettingsDTO.class, OidcClientDTO.class})
public class OidcSettingsProvider {

    private static final String APP = "keep";
    private static final String DEFAULT_CLIENT_ID = "fe-keep";
    private static final String DEFAULT_ROLES_CLAIM = "realm_access.roles";
    private static final String DEFAULT_SCOPE = "openid profile email";
    private static final String KEYCLOAK_CERTS = "/protocol/openid-connect/certs";
    private static final Duration TTL = Duration.ofMinutes(1);
    private static final OidcSettingsDTO EMPTY = new OidcSettingsDTO("", "", "", "", Map.of());

    private final JwtProperties environment;
    private final JwtConverterProperties converter;
    private final RestClient identity;
    private OidcSettingsDTO cached;
    private Instant fetchedAt = Instant.MIN;

    public OidcSettingsProvider(JwtProperties environment, JwtConverterProperties converter, IdentityProperties properties) {
        this.environment = environment;
        this.converter = converter;
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.identity = RestClient.builder().requestFactory(requestFactory).baseUrl(properties.baseUrl()).build();
    }

    public record TokenSettings(String issuerUrl, String jwksUrl, String expectedIssuer, String rolesClaim) {
        public boolean configured() {
            return !issuerUrl.isEmpty() || !jwksUrl.isEmpty();
        }
    }

    public TokenSettings tokenSettings() {
        if (fromEnvironment()) {
            var issuer = text(environment.issuerUri());
            var jwks = first(environment.jwkSetUri(), issuer + KEYCLOAK_CERTS);
            return new TokenSettings(issuer, jwks, "", first(converter.rolesClaim(), DEFAULT_ROLES_CLAIM));
        }
        var remote = remote();
        return new TokenSettings(text(remote.issuerUrl()), text(remote.jwksUrl()), text(remote.issuerUrl()),
                first(converter.rolesClaim(), remote.rolesClaim(), DEFAULT_ROLES_CLAIM));
    }

    public OidcClientDTO clientSettings() {
        var remote = remote();
        var clientId = remote.clients() == null ? null : remote.clients().get(APP);
        var rolesClaim = fromEnvironment() ? tokenSettings().rolesClaim()
                : first(converter.rolesClaim(), remote.rolesClaim(), DEFAULT_ROLES_CLAIM);
        return new OidcClientDTO(first(environment.issuerUri(), remote.issuerUrl()), first(clientId, DEFAULT_CLIENT_ID),
                first(remote.scope(), DEFAULT_SCOPE), rolesClaim);
    }

    private boolean fromEnvironment() {
        return !text(environment.issuerUri()).isEmpty() || !text(environment.jwkSetUri()).isEmpty();
    }

    private synchronized OidcSettingsDTO remote() {
        if (cached != null && Instant.now().isBefore(fetchedAt.plus(TTL))) {
            return cached;
        }
        try {
            var fetched = identity.get().uri("/v1/public/oidc").retrieve().body(OidcSettingsDTO.class);
            if (fetched != null && !(text(fetched.issuerUrl()).isEmpty() && text(fetched.jwksUrl()).isEmpty())) {
                cached = fetched;
                fetchedAt = Instant.now();
            }
        } catch (RestClientException e) {
            log.warn("Cannot read the OIDC configuration from api-identity: {}", e.getMessage());
            fetchedAt = Instant.now();
        }
        return cached == null ? EMPTY : cached;
    }

    private static String first(String... values) {
        for (var value : values) {
            if (!text(value).isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }
}
