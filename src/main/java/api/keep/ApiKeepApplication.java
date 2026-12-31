package api.keep;

import api.keep.shared.config.WebBindingRuntimeHints;
import api.keep.shared.config.properties.CorsProperties;
import api.keep.shared.config.properties.JwtConverterProperties;
import api.keep.shared.config.properties.IdentityProperties;
import api.keep.shared.config.properties.OcrProperties;
import api.keep.shared.config.properties.StorageProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableCaching
@EnableScheduling
@EnableConfigurationProperties({JwtConverterProperties.class, StorageProperties.class, CorsProperties.class,
        OcrProperties.class, IdentityProperties.class})
@ImportRuntimeHints(WebBindingRuntimeHints.class)

public class ApiKeepApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiKeepApplication.class, args);
    }

}
