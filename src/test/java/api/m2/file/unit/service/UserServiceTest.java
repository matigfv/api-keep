package api.m2.file.unit.service;

import api.m2.file.application.identity.port.IdentityClient;
import api.m2.file.dto.identity.UserLookupResponse;
import api.m2.file.dto.identity.UserMe;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.application.identity.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    IdentityClient identityClient;

    UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(identityClient);
    }

    @Test
    void getMe_delegatesToIdentityClient() {
        var me = UserMe.builder()
                .id(1L)
                .email("a@test.com")
                .givenName("A")
                .familyName("A")
                .userType("PERSONAL")
                .metadata(null)
                .build();
        when(identityClient.getMe()).thenReturn(me);

        var result = userService.getMe();

        assertThat(result).isEqualTo(me);
    }

    @Test
    void lookupUserByEmail_returnsWhatIdentityClientReturns() {
        var lookup = UserLookupResponse.builder()
                .id(1L)
                .email("a@test.com")
                .build();
        when(identityClient.lookupUser("a@test.com")).thenReturn(lookup);

        var result = userService.lookupUserByEmail("a@test.com");

        assertThat(result).isEqualTo(lookup);
    }

    @Test
    void lookupUserByEmail_translatesIdentityRejectionIntoEntityNotFound() {
        doThrow(new EntityNotFoundException("Not found"))
                .when(identityClient).lookupUser("nope@test.com");

        assertThatThrownBy(() -> userService.lookupUserByEmail("nope@test.com"))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
