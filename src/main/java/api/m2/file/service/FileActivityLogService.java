package api.m2.file.service;

import api.m2.file.entity.FileActivity;
import api.m2.file.enums.FileActivityAction;
import api.m2.file.repository.FileActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FileActivityLogService {

    private final FileActivityRepository fileActivityRepository;

    public void record(Long fileId, Long workspaceId, FileActivityAction action, String fileName,
                        Long actorUserId, String actorEmail, String detail) {
        fileActivityRepository.save(FileActivity.builder()
                .fileId(fileId)
                .workspaceId(workspaceId)
                .action(action)
                .fileName(fileName)
                .actorUserId(actorUserId)
                .actorEmail(actorEmail)
                .detail(detail)
                .build());
    }
}
