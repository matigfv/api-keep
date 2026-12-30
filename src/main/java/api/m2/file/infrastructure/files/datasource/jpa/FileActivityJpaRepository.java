package api.m2.file.infrastructure.files.datasource.jpa;

import api.m2.file.domain.files.FileActivity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FileActivityJpaRepository extends JpaRepository<FileActivity, Long> {
    List<FileActivity> findByFileIdOrderByCreatedAtDesc(Long fileId);
}
