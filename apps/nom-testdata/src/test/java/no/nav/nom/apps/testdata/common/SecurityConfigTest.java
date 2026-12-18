package no.nav.nom.apps.testdata.common;

import no.nav.nom.libs.test.MockOAuth2ServerInitializer;
import no.nav.security.mock.oauth2.MockOAuth2Server;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(SecurityConfigTest.TestConfiguration.class)
@ContextConfiguration(initializers = MockOAuth2ServerInitializer.class)
@TestPropertySource(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=${mock-oauth2-server.baseUrl}/test-issuer",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=${mock-oauth2-server.baseUrl}/test-issuer/jwks",
        "spring.security.oauth2.resourceserver.jwt.audiences=testdata-client",
        "nom.security.admin-group-id=9e0e2958-df7a-4376-83f3-9bcbec1f2650"
})
class SecurityConfigTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private MockOAuth2Server mockOAuth2Server;

    private MockMvc mvc;
    private MockOAuthTokens tokens;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("nom.security.pre-authorized-apps", () -> """
                [{"clientId":"admin-web-client","name":"dev-gcp:org:nom-admin-web"},
                 {"clientId":"token-tool-client","name":"dev-gcp:org:org-token-tool"},
                 {"clientId":"generator-client","name":"dev-gcp:nais:azure-token-generator"}]
                """);
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tokens = new MockOAuthTokens(mockOAuth2Server);
    }

    @ParameterizedTest
    @ValueSource(strings = {"admin-web-client", "token-tool-client", "generator-client"})
    void acceptsDelegatedAdminTokenFromEachAllowedClient(String client) throws Exception {
        var result = mvc.perform(get("/protected").header(HttpHeaders.AUTHORIZATION,
                        tokens.bearerToken(Map.of("azp", client))))
                .andExpect(status().isOk()).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void requiresToken() throws Exception {
        mvc.perform(get("/protected")).andExpect(status().isUnauthorized());
        mvc.perform(get("/protected").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requiresAdminGroupNotRoles() throws Exception {
        for (Object groups : List.of(List.of("other-group"), "not-a-group-list", List.of())) {
            mvc.perform(get("/protected").header(HttpHeaders.AUTHORIZATION, tokens.bearerToken(Map.of("groups", groups))))
                    .andExpect(status().isForbidden());
        }
        Map<String, Object> claims = new HashMap<>();
        claims.put("groups", null);
        claims.put("roles", List.of("NOM_ADMIN", MockOAuthTokens.ADMIN_GROUP));
        mvc.perform(get("/protected").header(HttpHeaders.AUTHORIZATION, tokens.bearerToken(claims)))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsWrongOrMissingAudience() throws Exception {
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of()), MockOAuthTokens.ISSUER_ID,
                List.of("nom-admin"), 300));
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of()), MockOAuthTokens.ISSUER_ID,
                List.of("api://" + MockOAuthTokens.AUDIENCE), 300));
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of()), MockOAuthTokens.ISSUER_ID, List.of(), 300));
    }

    @Test
    void rejectsWrongOrMissingIssuer() throws Exception {
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of()), "other-issuer",
                List.of(MockOAuthTokens.AUDIENCE), 300));
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of()), "missing-issuer",
                List.of(MockOAuthTokens.AUDIENCE), 300));
    }

    @Test
    void rejectsInvalidSignature() throws Exception {
        expectUnauthorized(tokens.tokenSignedWithDifferentIssuerKey());
    }

    @Test
    void requiresValidExpirationAndNotBefore() throws Exception {
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of()), MockOAuthTokens.ISSUER_ID,
                List.of(MockOAuthTokens.AUDIENCE), -120));
        expectUnauthorized(tokens.token(
                MockOAuthTokens.changes(Map.of("nbf", Instant.now().plusSeconds(120).getEpochSecond())),
                MockOAuthTokens.ISSUER_ID, List.of(MockOAuthTokens.AUDIENCE), 300));
    }

    @Test
    void rejectsAppOnlyTokenEvenWithAdminGroupAndSpoofedScope() throws Exception {
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of("idtyp", "app")),
                MockOAuthTokens.ISSUER_ID, List.of(MockOAuthTokens.AUDIENCE), 300));
        Map<String, Object> claims = new HashMap<>();
        claims.put("scp", null);
        claims.put("roles", List.of("defaultaccess"));
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(claims), MockOAuthTokens.ISSUER_ID,
                List.of(MockOAuthTokens.AUDIENCE), 300));
    }

    @Test
    void requiresDelegatedScopeAndUserIdentity() throws Exception {
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of("scp", "")),
                MockOAuthTokens.ISSUER_ID, List.of(MockOAuthTokens.AUDIENCE), 300));
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of("scp", "unrelated-scope")),
                MockOAuthTokens.ISSUER_ID, List.of(MockOAuthTokens.AUDIENCE), 300));
        Map<String, Object> claims = new HashMap<>();
        claims.put("oid", null);
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(claims), MockOAuthTokens.ISSUER_ID,
                List.of(MockOAuthTokens.AUDIENCE), 300));
    }

    @Test
    void rejectsUnknownCallingClient() throws Exception {
        expectUnauthorized(tokens.token(MockOAuthTokens.changes(Map.of("azp", "unknown-client")),
                MockOAuthTokens.ISSUER_ID, List.of(MockOAuthTokens.AUDIENCE), 300));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/internal/health/liveness", "/internal/health/readiness", "/internal/prometheus",
            "/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs", "/v3/api-docs/swagger-config"})
    void permitsOnlySpecifiedOperationalAndDocumentationRoutes(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/internal/other", "/internal/health", "/internal/health/liveness/other", "/error"})
    void doesNotOpenBroadRoutePrefixes(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    private void expectUnauthorized(String token) throws Exception {
        mvc.perform(get("/protected").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }


    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableConfigurationProperties(OAuth2ResourceServerProperties.class)
    @Import({SecurityConfig.class, TestController.class})
    static class TestConfiguration {
    }

    @RestController
    static class TestController {
        @GetMapping({"/protected", "/internal/health/liveness", "/internal/health/readiness", "/internal/prometheus",
                "/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs", "/v3/api-docs/swagger-config",
                "/internal/other", "/internal/health", "/internal/health/liveness/other", "/error"})
        String response() {
            return "ok";
        }
    }
}
