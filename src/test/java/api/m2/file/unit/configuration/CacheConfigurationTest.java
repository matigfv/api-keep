package api.m2.file.unit.configuration;

import api.m2.file.shared.config.CacheConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCache;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CacheConfigurationTest {

    private final ConcurrentMapCache cache = new ConcurrentMapCache("user");
    private final RuntimeException failure = new IllegalStateException("unreadable");

    @Test
    void treatsAnUnreadableEntryAsAMissButStillFailsWhenItCannotEvict() {
        var handler = new CacheConfiguration().errorHandler();

        assertThatCode(() -> handler.handleCacheGetError(failure, cache, "me")).doesNotThrowAnyException();
        assertThatThrownBy(() -> handler.handleCacheEvictError(failure, cache, "me")).isSameAs(failure);
    }
}
