package api.m2.file.service;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SourceAppResolver {

    private static final String APP_CLAIM = "app";

    public Optional<String> resolveCallingApp() {
        return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(JwtAuthenticationToken.class::cast)
                .map(auth -> auth.getToken().getClaimAsString(APP_CLAIM));
    }
}
