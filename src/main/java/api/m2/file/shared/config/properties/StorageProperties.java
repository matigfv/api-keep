package api.m2.file.shared.config.properties;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties(prefix = "app.storage")
@Builder
public record StorageProperties(String basePath, DataSize maxFileSize, DataSize workspaceQuota) {
}
