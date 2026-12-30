package api.m2.file.infrastructure.connections;

import api.m2.file.domain.connections.ConnectionShare;
import api.m2.file.domain.connections.ConnectionShareRepository;
import api.m2.file.infrastructure.connections.datasource.jpa.ConnectionShareJpaRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JpaConnectionShareRepository implements ConnectionShareRepository {

    private final ConnectionShareJpaRepository repository;

    @Override
    public List<ConnectionShare> findByConnectionId(Long connectionId) {
        return repository.findByConnectionId(connectionId);
    }

    @Override
    public Optional<ConnectionShare> findByConnectionIdAndFileId(Long connectionId, Long fileId) {
        return repository.findByConnectionIdAndFileId(connectionId, fileId);
    }

    @Override
    public void deleteByConnectionId(Long connectionId) {
        repository.deleteByConnectionId(connectionId);
    }

    @Override
    public ConnectionShare save(ConnectionShare entity) {
        return repository.save(entity);
    }

    @Override
    public void delete(ConnectionShare entity) {
        repository.delete(entity);
    }
}
