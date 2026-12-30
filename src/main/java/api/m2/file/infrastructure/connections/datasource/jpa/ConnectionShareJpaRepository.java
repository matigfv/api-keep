package api.m2.file.infrastructure.connections.datasource.jpa;

import api.m2.file.domain.connections.ConnectionShare;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConnectionShareJpaRepository extends JpaRepository<ConnectionShare, Long> {

    List<ConnectionShare> findByConnectionId(Long connectionId);

    Optional<ConnectionShare> findByConnectionIdAndFileId(Long connectionId, Long fileId);

    void deleteByConnectionId(Long connectionId);
}
