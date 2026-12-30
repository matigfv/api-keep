package api.m2.file.infrastructure.files;

import api.m2.file.domain.files.FileActivity;
import api.m2.file.domain.files.FileActivityRepository;
import api.m2.file.infrastructure.files.datasource.jpa.FileActivityJpaRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JpaFileActivityRepository implements FileActivityRepository {

    private final FileActivityJpaRepository repository;

    @Override
    public List<FileActivity> findByFileIdOrderByCreatedAtDesc(Long fileId) {
        return repository.findByFileIdOrderByCreatedAtDesc(fileId);
    }

    @Override
    public FileActivity save(FileActivity entity) {
        return repository.save(entity);
    }
}
