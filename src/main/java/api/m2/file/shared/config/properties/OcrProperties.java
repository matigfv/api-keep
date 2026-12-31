package api.m2.file.shared.config.properties;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.ocr")
@Builder
public record OcrProperties(boolean enabled, String command, Duration timeout) {
}
