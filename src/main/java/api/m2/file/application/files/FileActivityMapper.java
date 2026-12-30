package api.m2.file.application.files;

import api.m2.file.domain.files.FileActivity;
import api.m2.file.dto.files.FileActivityResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface FileActivityMapper {

    FileActivityResponse toResponse(FileActivity activity);
}
