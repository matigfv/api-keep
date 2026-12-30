package api.m2.file.domain.files;

import java.util.List;

public interface FileActivityRepository {

    List<FileActivity> findByFileIdOrderByCreatedAtDesc(Long fileId);

    FileActivity save(FileActivity entity);
}
