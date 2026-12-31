package api.keep.application.files;

import api.keep.domain.files.FileActivity;
import api.keep.dto.files.FileActivityResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface FileActivityMapper {

    FileActivityResponse toResponse(FileActivity activity);
}
