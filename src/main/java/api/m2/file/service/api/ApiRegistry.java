package api.m2.file.service.api;

import api.m2.file.clients.identity.response.ApiDTO;
import api.m2.file.entity.AppFileShare;
import api.m2.file.repository.AppFileShareRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

@Component
@RequiredArgsConstructor
public class ApiRegistry {

    private final IdentityApis identityApis;
    private final AppFileShareRepository shareRepository;
    private final Set<String> migrated = ConcurrentHashMap.newKeySet();

    public Optional<Long> idOf(String name) {
        Optional<Long> id = find(api -> api.name().equals(name)).map(ApiDTO::id);
        id.ifPresent(value -> {
            if (migrated.add(name)) {
                shareRepository.assignApiId(name, value);
            }
        });
        return id;
    }

    public String nameOf(AppFileShare share) {
        if (share.getApiName() != null) {
            return share.getApiName();
        }
        return find(api -> api.id().equals(share.getApiId())).map(ApiDTO::name)
                .orElse(String.valueOf(share.getApiId()));
    }

    private Optional<ApiDTO> find(Predicate<ApiDTO> matches) {
        Optional<ApiDTO> found = identityApis.all().stream().filter(matches).findFirst();
        if (found.isPresent()) {
            return found;
        }
        identityApis.refresh();
        return identityApis.all().stream().filter(matches).findFirst();
    }
}
