package api.m2.file.application.identity;

import api.m2.file.infrastructure.identity.IdentityClient;
import api.m2.file.dto.identity.UserToAdd;
import api.m2.file.dto.identity.UserLookupResponse;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.config.CacheConfiguration;
import api.m2.file.domain.identity.UserType;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.shared.exception.PermissionDeniedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientResponseException;

import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserService {

    private final IdentityClient identityClient;
    private static final String EMAIL_CLAIM = "email";
    private static final String GIVEN_NAME_CLAIM = "given_name";
    private static final String FAMILY_NAME_CLAIM = "family_name";

    @Transactional
    @Cacheable(cacheNames = CacheConfiguration.USER_CACHE, key = "'me:' + @userService.getAuthenticatedEmail()")
    public UserMe getMe() {
        return identityClient.getMe();
    }

    @CacheEvict(cacheNames = CacheConfiguration.USER_CACHE, key = "'me:' + @userService.getAuthenticatedEmail()")
    public void evictMe() {
    }

    public String getAuthenticatedEmail() {
        return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .filter(Authentication::isAuthenticated)
                .map(Authentication::getName)
                .orElseThrow(() -> new PermissionDeniedException("Usuario no autenticado"));
    }

    public UserLookupResponse lookupUserByEmail(String email) {
        try {
            return identityClient.lookupUser(email);
        } catch (RestClientResponseException e) {
            throw new EntityNotFoundException("No existe ningún usuario con el email '" + email + "'");
        }
    }

    public UserToAdd buildUserToAdd() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();

        if (!(auth instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken jwtAuth)) {
            throw new PermissionDeniedException("Usuario no autenticado");
        }

        var jwt = jwtAuth.getToken();
        String email = jwt.getClaimAsString(EMAIL_CLAIM);
        String givenName = jwt.getClaimAsString(GIVEN_NAME_CLAIM);
        String familyName = jwt.getClaimAsString(FAMILY_NAME_CLAIM);

        return UserToAdd.builder()
                .email(email)
                .givenName(givenName)
                .familyName(familyName)
                .isFirstLogin(true)
                .userType(UserType.PERSONAL)
                .build();
    }
}
