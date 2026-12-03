package api.m2.file.unit.service;

import api.m2.file.clients.identity.response.ApiDTO;
import api.m2.file.repository.AppFileShareRepository;
import api.m2.file.service.api.ApiRegistry;
import api.m2.file.service.api.IdentityApis;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApiRegistryTest {

    private final IdentityApis identityApis = mock(IdentityApis.class);
    private final AppFileShareRepository shares = mock(AppFileShareRepository.class);
    private final ApiRegistry registry = new ApiRegistry(identityApis, shares);

    @Test
    void idOf_backfillsLegacyRowsOnlyOnce() {
        when(identityApis.all()).thenReturn(List.of(new ApiDTO(7L, "eva-client")));

        assertThat(registry.idOf("eva-client")).contains(7L);
        assertThat(registry.idOf("eva-client")).contains(7L);

        verify(shares, times(1)).assignApiId("eva-client", 7L);
    }

    @Test
    void idOf_refreshesTheCacheBeforeGivingUp() {
        when(identityApis.all()).thenReturn(List.of(), List.of(new ApiDTO(8L, "new-app")));

        assertThat(registry.idOf("new-app")).contains(8L);

        verify(identityApis).refresh();
    }
}
