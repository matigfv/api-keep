package api.m2.file.repository;

import api.m2.file.entity.ConnectionShare;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConnectionShareRepository extends JpaRepository<ConnectionShare, Long> {

    List<ConnectionShare> findByConnectionId(Long connectionId);

    Optional<ConnectionShare> findByConnectionIdAndFileId(Long connectionId, Long fileId);

    void deleteByConnectionId(Long connectionId);
}
