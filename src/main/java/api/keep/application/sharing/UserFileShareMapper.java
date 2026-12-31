package api.keep.application.sharing;

import api.keep.domain.sharing.UserFileShare;
import api.keep.dto.sharing.UserFileShareResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserFileShareMapper {

    UserFileShareResponse toResponse(UserFileShare share);
}
