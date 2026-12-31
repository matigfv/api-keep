package api.m2.file.dto.identity;

import java.util.Map;

public record OidcSettingsDTO(String issuerUrl, String jwksUrl, String rolesClaim, String scope, Map<String, String> clients) {
}
