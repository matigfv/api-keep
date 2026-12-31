package api.m2.file.unit.security;

import api.m2.file.dto.identity.TokenSettings;
import api.m2.file.shared.config.properties.CorsProperties;
import api.m2.file.shared.config.properties.JwtConverterProperties;
import api.m2.file.shared.security.JwtAuthenticationConverter;
import api.m2.file.shared.security.SecurityConfiguration;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityConfigurationTest {

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Mvc.class, SecurityConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/index.html", "/config.js", "/logo.png", "/assets/app.js", "/apis/logo_identity.png",
            "/403", "/favorites", "/files/12", "/help", "/onboarding", "/recent", "/settings", "/shared-with-me",
            "/shared/7", "/trash", "/v1/public/oidc"})
    void frontendFilesAndRoutesArePublic(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/unknown", "/build.gradle", "/internal/report", "/v1/folders/tree", "/files/1/other"})
    void anyOtherGetNeedsAToken(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @EnableWebMvc
    static class Mvc {

        @Bean
        org.springframework.security.oauth2.jwt.JwtDecoder jwtDecoder() {
            return token -> {
                throw new org.springframework.security.oauth2.jwt.BadJwtException("rejected");
            };
        }

        @Bean
        CorsProperties corsProperties() {
            return CorsProperties.builder()
                    .allowedOrigins(List.of("http://localhost:5173"))
                    .build();
        }

        @Bean
        JwtAuthenticationConverter jwtAuthenticationConverter() {
            return new JwtAuthenticationConverter(JwtConverterProperties.builder()
                    .principleAttribute("email")
                    .build(), provider("roles"));
        }
    }

    private static api.m2.file.shared.security.OidcSettingsProvider provider(String rolesClaim) {
        var provider = org.mockito.Mockito.mock(api.m2.file.shared.security.OidcSettingsProvider.class);
        var settings = TokenSettings.builder()
                .issuerUrl("")
                .jwksUrl("")
                .rolesClaim(rolesClaim)
                .build();
        org.mockito.Mockito.lenient().when(provider.tokenSettings()).thenReturn(settings);
        return provider;
    }
}
