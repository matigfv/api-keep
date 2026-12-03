package api.m2.file.repository;

import api.m2.file.entity.AppFileShare;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface AppFileShareRepository extends JpaRepository<AppFileShare, Long> {
    List<AppFileShare> findByFileId(Long fileId);

    List<AppFileShare> findByApiId(Long apiId);

    List<AppFileShare> findByFileIdIn(List<Long> fileIds);

    Optional<AppFileShare> findByFileIdAndApiId(Long fileId, Long apiId);

    boolean existsByFileIdAndApiId(Long fileId, Long apiId);

    @Transactional
    @Modifying
    @Query("update AppFileShare s set s.apiId = :apiId, s.apiName = null where s.apiName = :apiName")
    void assignApiId(@Param("apiName") String apiName, @Param("apiId") Long apiId);
}
