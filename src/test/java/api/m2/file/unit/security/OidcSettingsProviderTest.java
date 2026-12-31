package api.m2.file.unit.security;

import api.m2.file.shared.config.properties.JwtConverterProperties;
import api.m2.file.shared.config.properties.JwtProperties;
import api.m2.file.shared.config.properties.IdentityProperties;
import api.m2.file.shared.security.OidcSettingsProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class OidcSettingsProviderTest {

    private static final String STORED = """
            {"issuerUrl":"https://id.example.test","jwksUrl":"http://id.internal/certs","rolesClaim":"groups",
             "scope":"openid email","clients":{"keep":"my-keep"}}""";

    private final AtomicInteger calls = new AtomicInteger();
    private HttpServer identity;

    @BeforeEach
    void start() throws IOException {
        identity = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identity.createContext("/v1/public/oidc", exchange -> {
            calls.incrementAndGet();
            var body = STORED.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        identity.start();
    }

    @AfterEach
    void stop() {
        identity.stop(0);
    }

    private OidcSettingsProvider provider(JwtProperties environment) {
        var url = "http://127.0.0.1:" + identity.getAddress().getPort();
        return new OidcSettingsProvider(environment, new JwtConverterProperties("email", ""),
                new IdentityProperties(url, Duration.ofSeconds(2), Duration.ofSeconds(2)));
    }

    @Test
    void takesWhatIdentityStoresWhenTheEnvironmentSaysNothing() {
        var provider = provider(new JwtProperties("", ""));

        var token = provider.tokenSettings();
        var client = provider.clientSettings();

        assertThat(token.jwksUrl()).isEqualTo("http://id.internal/certs");
        assertThat(token.expectedIssuer()).isEqualTo("https://id.example.test");
        assertThat(client.clientId()).isEqualTo("my-keep");
        assertThat(client.issuerUrl()).isEqualTo("https://id.example.test");
        assertThat(client.rolesClaim()).isEqualTo("groups");
        assertThat(calls).hasValue(1);
    }

    @Test
    void theEnvironmentWinsAndTokensNeverDependOnIdentity() {
        var token = provider(new JwtProperties("https://env.example.test/realms/m2", "")).tokenSettings();

        assertThat(token.jwksUrl()).isEqualTo("https://env.example.test/realms/m2/protocol/openid-connect/certs");
        assertThat(token.rolesClaim()).isEqualTo("realm_access.roles");
        assertThat(token.expectedIssuer()).isEmpty();
        assertThat(calls).hasValue(0);
    }
}
