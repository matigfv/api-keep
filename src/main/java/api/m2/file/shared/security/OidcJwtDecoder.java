package api.m2.file.shared.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OidcJwtDecoder implements JwtDecoder {

    private final OidcSettingsProvider provider;
    private volatile Built built;

    private record Built(OidcSettingsProvider.TokenSettings source, JwtDecoder decoder) {
    }

    @Override
    public Jwt decode(String token) {
        var settings = provider.tokenSettings();
        if (!settings.configured()) {
            throw new BadJwtException("OIDC is not configured");
        }
        var current = built;
        if (current == null || !current.source().equals(settings)) {
            current = new Built(settings, build(settings));
            built = current;
        }
        return current.decoder().decode(token);
    }

    private static JwtDecoder build(OidcSettingsProvider.TokenSettings settings) {
        var builder = settings.jwksUrl().isEmpty()
                ? NimbusJwtDecoder.withIssuerLocation(settings.issuerUrl())
                : NimbusJwtDecoder.withJwkSetUri(settings.jwksUrl());
        var decoder = builder.jwsAlgorithm(SignatureAlgorithm.RS256).build();
        if (!settings.expectedIssuer().isEmpty()) {
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(settings.expectedIssuer()));
        }
        return decoder;
    }
}
