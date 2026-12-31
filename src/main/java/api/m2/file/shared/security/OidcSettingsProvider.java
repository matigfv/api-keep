package api.m2.file.shared.security;

import org.apache.commons.lang3.StringUtils;
import api.m2.file.dto.identity.TokenSettings;
import api.m2.file.dto.identity.OidcClientDTO;
import api.m2.file.dto.identity.OidcSettingsDTO;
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
    private static final Duration TTL = Duration.ofMinutes(1);
    private static final OidcSettingsDTO EMPTY = OidcSettingsDTO.builder()
            .issuerUrl("")
            .jwksUrl("")
            .rolesClaim("")
            .scope("")
            .clients(Map.of())
            .build();

    private final RestClient identity;
    private OidcSettingsDTO cached;
    private Instant fetchedAt = Instant.MIN;

    public OidcSettingsProvider(IdentityProperties properties) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.identity = RestClient.builder().requestFactory(requestFactory).baseUrl(properties.baseUrl()).build();
    }

    public TokenSettings tokenSettings() {
        var remote = remote();
        return TokenSettings.builder()
                .issuerUrl(StringUtils.trimToEmpty(remote.issuerUrl()))
                .jwksUrl(StringUtils.trimToEmpty(remote.jwksUrl()))
                .rolesClaim(StringUtils.defaultIfBlank(StringUtils.trim(remote.rolesClaim()), DEFAULT_ROLES_CLAIM))
                .build();
    }

    public OidcClientDTO clientSettings() {
        var remote = remote();
        var clientId = remote.clients() == null ? null : remote.clients().get(APP);
        return OidcClientDTO.builder()
                .issuerUrl(StringUtils.trimToEmpty(remote.issuerUrl()))
                .clientId(StringUtils.defaultIfBlank(StringUtils.trim(clientId), DEFAULT_CLIENT_ID))
                .scope(StringUtils.defaultIfBlank(StringUtils.trim(remote.scope()), DEFAULT_SCOPE))
                .rolesClaim(StringUtils.defaultIfBlank(StringUtils.trim(remote.rolesClaim()), DEFAULT_ROLES_CLAIM))
                .build();
    }

    private synchronized OidcSettingsDTO remote() {
        if (cached != null && Instant.now().isBefore(fetchedAt.plus(TTL))) {
            return cached;
        }
        try {
            var fetched = identity.get().uri("/v1/public/oidc").retrieve().body(OidcSettingsDTO.class);
            if (fetched != null && !StringUtils.isAllBlank(fetched.issuerUrl(), fetched.jwksUrl())) {
                cached = fetched;
                fetchedAt = Instant.now();
            }
        } catch (RestClientException e) {
            log.warn("Cannot read the OIDC configuration from api-identity: {}", e.getMessage());
            fetchedAt = Instant.now();
        }
        return cached == null ? EMPTY : cached;
    }
}
