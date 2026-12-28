package api.m2.file.configuration.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.ocr")
public record OcrProperties(boolean enabled, String command, Duration timeout) {
}
