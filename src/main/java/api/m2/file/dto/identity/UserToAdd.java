package api.m2.file.dto.identity;

import api.m2.file.domain.identity.UserType;
import lombok.Builder;

@Builder
public record UserToAdd(Long id, String email, String givenName, String familyName, boolean isFirstLogin, UserType userType) {
}
