package api.m2.file.service.api;

import api.m2.file.clients.identity.IdentityClient;
import api.m2.file.clients.identity.response.ApiDTO;
import api.m2.file.configuration.CacheConfiguration;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class IdentityApis {

    private final IdentityClient identityClient;

    @Cacheable(cacheNames = CacheConfiguration.APIS_CACHE, key = "'all'")
    public List<ApiDTO> all() {
        return new ArrayList<>(identityClient.getApis());
    }

    @CacheEvict(cacheNames = CacheConfiguration.APIS_CACHE, allEntries = true)
    public void refresh() {
    }
}
