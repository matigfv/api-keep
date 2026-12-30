package api.m2.file.shared.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String basePath, DataSize maxFileSize, DataSize workspaceQuota) {
}
