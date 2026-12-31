package api.m2.file.unit.configuration;

import api.m2.file.dto.identity.IntrospectRequest;
import api.m2.file.infrastructure.identity.IdentityClientConfig;
import api.m2.file.shared.config.properties.IdentityProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentityClientTimeoutTest {

    @Test
    void anIdentityThatDoesNotAnswerDoesNotHoldTheCaller() throws IOException {
        var release = new CountDownLatch(1);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                release.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            var client = new IdentityClientConfig().identityClient(
                    IdentityProperties.builder()
                            .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                            .connectTimeout(Duration.ofSeconds(1))
                            .readTimeout(Duration.ofMillis(200))
                            .build(),
                    JsonMapper.builder().build());

            assertThatThrownBy(() -> client.introspect(IntrospectRequest.builder()
                    .key("key")
                    .build()))
                    .isInstanceOf(RestClientException.class);
        } finally {
            release.countDown();
            server.stop(0);
        }
    }
}
