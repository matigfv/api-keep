package api.m2.file.infrastructure.identity;

import org.apache.commons.lang3.Strings;
import api.m2.file.shared.config.properties.IdentityProperties;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.shared.exception.EntityAlreadyExistsException;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.shared.exception.ErrorResponse;
import api.m2.file.shared.exception.PermissionDeniedException;
import api.m2.file.shared.exception.ServiceException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;

@Configuration
public class IdentityClientConfig {

    private static final String BEARER_PREFIX = "Bearer ";
    /** Called with an API key and no user session, so there is no token to forward. */
    private static final String INTROSPECT_PATH = "/v1/api-keys/introspect";
    private static final String UNKNOWN_ERROR_DETAIL = "Error desconocido al comunicarse con api-identity";
    private static final int HTTP_BAD_REQUEST = 400;
    private static final int HTTP_UNAUTHORIZED = 401;
    private static final int HTTP_FORBIDDEN = 403;
    private static final int HTTP_NOT_FOUND = 404;
    private static final int HTTP_CONFLICT = 409;

    @Bean
    public IdentityHttpClient identityClient(IdentityProperties properties, JsonMapper jsonMapper) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requestFactory.setReadTimeout(properties.readTimeout());
        var restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(properties.baseUrl())
                .requestInterceptor((request, body, execution) -> {
                    if (!Strings.CS.endsWith(request.getURI().getPath(), INTROSPECT_PATH)) {
                        request.getHeaders().add(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + this.getCurrentToken());
                    }
                    return execution.execute(request, body);
                })
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) ->
                        this.handleErrorResponse(response, jsonMapper))
                .build();
        var adapter = RestClientAdapter.create(restClient);
        var factory = HttpServiceProxyFactory.builderFor(adapter).build();
        return factory.createClient(IdentityHttpClient.class);
    }

    private String getCurrentToken() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwtAuth) {
            return jwtAuth.getToken().getTokenValue();
        }

        throw new PermissionDeniedException("Usuario no autenticado");
    }

    private void handleErrorResponse(ClientHttpResponse response, JsonMapper jsonMapper) throws IOException {
        String detail = this.extractDetail(response, jsonMapper);
        int statusCode = response.getStatusCode().value();

        throw switch (statusCode) {
            case HTTP_CONFLICT -> new EntityAlreadyExistsException(detail);
            case HTTP_NOT_FOUND -> new EntityNotFoundException(detail);
            case HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> new PermissionDeniedException(detail);
            case HTTP_BAD_REQUEST -> new BusinessException(detail);
            default -> new ServiceException("Error al comunicarse con api-identity: " + detail);
        };
    }

    private String extractDetail(ClientHttpResponse response, JsonMapper jsonMapper) {
        try (var body = response.getBody()) {
            return jsonMapper.readValue(body, ErrorResponse.class).detail();
        } catch (IOException | JacksonException e) {
            return UNKNOWN_ERROR_DETAIL;
        }
    }
}
