package no.nav.nom.apps.testdata.testsett;

import no.nav.nom.apps.testdata.common.AuditService;
import no.nav.nom.apps.testdata.common.MockOAuthTokens;
import no.nav.nom.apps.testdata.common.SecurityConfig;
import no.nav.nom.apps.testdata.common.repository.Audit;
import no.nav.nom.libs.test.MockOAuth2ServerInitializer;
import no.nav.security.mock.oauth2.MockOAuth2Server;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.LocalDateTime;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(TestSettAdminControllerTest.TestConfiguration.class)
@ContextConfiguration(initializers = MockOAuth2ServerInitializer.class)
@TestPropertySource(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=${mock-oauth2-server.baseUrl}/test-issuer",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=${mock-oauth2-server.baseUrl}/test-issuer/jwks",
        "spring.security.oauth2.resourceserver.jwt.audiences=testdata-client",
        "nom.security.admin-group-id=9e0e2958-df7a-4376-83f3-9bcbec1f2650"
})
class TestSettAdminControllerTest {

    private static final String PATH = "/api/admin/testsett";
    private static final TestSett TEST_SETT = new TestSett(
        42,
        new TestSett.Data("Syntetisk sett", "Beskrivelse"),
        new Audit(
            LocalDateTime.of(2026, 1, 2, 12, 0),
            "synthetic-user",
            LocalDateTime.of(2026, 1, 2, 12, 0),
            "synthetic-user")
    );

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private TestSettService testSettService;
    @Autowired
    private MockOAuth2Server mockOAuth2Server;

    private MockMvc mvc;
    private MockOAuthTokens tokens;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("nom.security.pre-authorized-apps", () -> "[{\"clientId\":\"admin-web-client\"}]");
    }

    @BeforeEach
    void setUp() {
        reset(testSettService);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tokens = new MockOAuthTokens(mockOAuth2Server);
    }

    @Test
    void rejectsUnauthenticatedRequests() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(validRequest()))
            .andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/42")).andExpect(status().isUnauthorized());
        verifyNoInteractions(testSettService);
    }

    @Test
    void rejectsNonAdminRequests() throws Exception {
        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.nonAdminBearerToken())
                .contentType(MediaType.APPLICATION_JSON).content(validRequest()))
            .andExpect(status().isForbidden());
        mvc.perform(get(PATH + "/42").header(HttpHeaders.AUTHORIZATION, tokens.nonAdminBearerToken()))
            .andExpect(status().isForbidden());
        verifyNoInteractions(testSettService);
    }

    @Test
    void createsTestSetAndReturnsCreatedResource() throws Exception {
        given(testSettService.opprett(new TestSett.Data("Syntetisk sett", "Beskrivelse"))).willReturn(TEST_SETT);

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON).content(validRequest()))
            .andExpect(status().isCreated())
            .andExpect(header().string(HttpHeaders.LOCATION, "/api/admin/testsett/42"))
            .andExpect(jsonPath("$.id").value(42))
            .andExpect(jsonPath("$.data.navn").value("Syntetisk sett"))
            .andExpect(jsonPath("$.data.beskrivelse").value("Beskrivelse"));

        verify(testSettService).opprett(new TestSett.Data("Syntetisk sett", "Beskrivelse"));
    }

    @Test
    void getsTestSet() throws Exception {
        given(testSettService.hent(42)).willReturn(TEST_SETT);

        mvc.perform(get(PATH + "/42").header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(42));
    }

    @Test
    void returnsNotFoundForUnknownTestSet() throws Exception {
        given(testSettService.hent(404)).willThrow(new NoSuchElementException("private-id-404"));

        mvc.perform(get(PATH + "/404").header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Testsettet finnes ikke"))
            .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("private-id-404"));
    }

    @Test
    void rejectsBlankNameWithoutCallingService() throws Exception {
        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"navn\":\"  \",\"beskrivelse\":\"private-description\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Navn må være satt"))
            .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                .doesNotContain("private-description"));
        verifyNoInteractions(testSettService);
    }

    @Test
    void rejectsMalformedJsonWithoutCallingService() throws Exception {
        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"navn\":\"private-name\""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("Forespørselen inneholder ugyldig JSON"))
            .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("private-name"));
        verifyNoInteractions(testSettService);
    }

    @Test
    void mapsDuplicateNameToSanitizedConflict() throws Exception {
        given(testSettService.opprett(new TestSett.Data("Syntetisk sett", "Beskrivelse")))
            .willThrow(new DataIntegrityViolationException("Key (navn)=(private-name) already exists"));

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON).content(validRequest()))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.detail").value("Testsett med samme navn finnes"))
            .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                .doesNotContain("private-name"));
    }

    private static String validRequest() {
        return "{\"navn\":\"Syntetisk sett\",\"beskrivelse\":\"Beskrivelse\"}";
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableConfigurationProperties(OAuth2ResourceServerProperties.class)
    @Import({SecurityConfig.class, TestSettAdminController.class})
    static class TestConfiguration {
        @Bean
        TestSettService testSettService() {
            return mock(TestSettService.class);
        }
    }
}
