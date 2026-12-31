package api.keep.infrastructure.files;

import api.keep.domain.files.FileActivity;
import api.keep.domain.files.FileActivityRepository;
import api.keep.infrastructure.files.datasource.jpa.FileActivityJpaRepository;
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
