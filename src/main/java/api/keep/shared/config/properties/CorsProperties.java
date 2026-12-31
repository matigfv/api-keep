package api.keep.shared.config.properties;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app.cors")
@Builder
public record CorsProperties(List<String> allowedOrigins) {
}
