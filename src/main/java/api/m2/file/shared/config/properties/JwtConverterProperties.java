package api.m2.file.shared.config.properties;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "jwt.auth.converter")
@Builder
public record JwtConverterProperties(String principleAttribute) {
}
