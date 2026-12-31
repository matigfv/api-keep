package api.m2.file.api.identity;

import api.m2.file.dto.identity.OidcClientDTO;
import api.m2.file.shared.security.OidcSettingsProvider;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/public/oidc")
public class OidcController {

    private final OidcSettingsProvider provider;

    @Operation(summary = "OIDC settings the frontend needs to sign in (public, no secrets)")
    @GetMapping
    public OidcClientDTO current() {
        return provider.clientSettings();
    }
}
