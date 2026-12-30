package api.m2.file.shared.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "identity")
public record IdentityProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
}
