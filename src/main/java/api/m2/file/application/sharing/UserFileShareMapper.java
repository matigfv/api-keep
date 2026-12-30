package api.m2.file.application.sharing;

import api.m2.file.domain.sharing.UserFileShare;
import api.m2.file.dto.sharing.UserFileShareResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserFileShareMapper {

    UserFileShareResponse toResponse(UserFileShare share);
}
