package api.m2.file.domain.connections;

import java.util.List;
import java.util.Optional;

public interface ConnectionShareRepository {

    List<ConnectionShare> findByConnectionId(Long connectionId);

    Optional<ConnectionShare> findByConnectionIdAndFileId(Long connectionId, Long fileId);

    void deleteByConnectionId(Long connectionId);

    ConnectionShare save(ConnectionShare entity);

    void delete(ConnectionShare entity);
}
