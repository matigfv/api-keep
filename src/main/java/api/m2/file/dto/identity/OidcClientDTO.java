package api.m2.file.dto.identity;

public record OidcClientDTO(String issuerUrl, String clientId, String scope, String rolesClaim) {
}
