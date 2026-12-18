package no.nav.nom.apps.testdata.orgenhet;

import no.nav.nom.apps.testdata.common.MockOAuthTokens;
import no.nav.nom.apps.testdata.common.SecurityConfig;
import no.nav.nom.libs.test.MockOAuth2ServerInitializer;
import no.nav.security.mock.oauth2.MockOAuth2Server;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(OrgenhetImportControllerTest.TestConfiguration.class)
@ContextConfiguration(initializers = MockOAuth2ServerInitializer.class)
@TestPropertySource(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=${mock-oauth2-server.baseUrl}/test-issuer",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=${mock-oauth2-server.baseUrl}/test-issuer/jwks",
        "spring.security.oauth2.resourceserver.jwt.audiences=testdata-client",
        "nom.security.admin-group-id=9e0e2958-df7a-4376-83f3-9bcbec1f2650"
})
class OrgenhetImportControllerTest {

    private static final String PATH = "/api/admin/orgenheter/import";
    private static final List<OrgenhetState.Data> ENHETER = List.of(
            new OrgenhetState.Data(0, null, "fid", "orgenhet-id", "Navn", null, null,
                    null, null, null, null, null, null, null, null));

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private OrgenhetImportLeser leser;
    @Autowired
    private OrgenhetImportWriter writer;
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
        reset(leser, writer);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tokens = new MockOAuthTokens(mockOAuth2Server);
    }

    @Test
    void rejectsUnauthenticatedRequest() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(validRequest(false)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(leser, writer);
    }

    @Test
    void rejectsAuthenticatedNonAdminRequest() throws Exception {
        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.nonAdminBearerToken())
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest(false)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(leser, writer);
    }

    @Test
    void importsWithAppendModeAndReturnsCounts() throws Exception {
        given(leser.les("units.json")).willReturn(ENHETER);
        given(writer.importer(42L, false, ENHETER)).willReturn(new OrgenhetImportWriter.Resultat(7, 7, 12));

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest(false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.antallEnheterIFil").value(7))
                .andExpect(jsonPath("$.antallOpprettet").value(7))
                .andExpect(jsonPath("$.antallTotalt").value(12));

        verify(leser).les("units.json");
        verify(writer).importer(42L, false, ENHETER);
    }

    @Test
    void importsWithReplaceMode() throws Exception {
        given(leser.les("units.json")).willReturn(ENHETER);
        given(writer.importer(42L, true, ENHETER)).willReturn(new OrgenhetImportWriter.Resultat(1, 1, 1));

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest(true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.antallEnheterIFil").value(1));

        verify(leser).les("units.json");
        verify(writer).importer(42L, true, ENHETER);
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void rejectsMissingOrInvalidRequiredFieldsWithoutImport(String request) throws Exception {
        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(leser, writer);
    }

    static Stream<String> invalidRequests() {
        return Stream.of(
                "{\"filnavn\":\"units.json\",\"erstattEksisterende\":false}",
                "{\"filnavn\":\"units.json\",\"testSettId\":0,\"erstattEksisterende\":false}",
                "{\"filnavn\":\"units.json\",\"testSettId\":-1,\"erstattEksisterende\":false}",
                "{\"filnavn\":\"units.json\",\"testSettId\":42}",
                "{\"filnavn\":\"units.json\",\"testSettId\":42,\"erstattEksisterende\":null}",
                "{\"filnavn\":\" ",
                "{\"filnavn\":\"units.json\",\"testSettId\":42,\"erstattEksisterende\":\"yes\"}");
    }

    @Test
    void malformedJsonReturnsSanitizedProblemDetail() throws Exception {
        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filnavn\":\"private-name.json\",\"testSettId\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Forespørselen inneholder ugyldig JSON eller mangler obligatoriske felt"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("private-name.json"));
        verifyNoInteractions(leser, writer);
    }

    @ParameterizedTest
    @MethodSource("readerFailures")
    void readerFailuresReturnProblemDetailAndDoNotCallWriter(int statusCode) throws Exception {
        given(leser.les("units.json")).willThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.valueOf(statusCode), "raw-exception-secret"));

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest(false)))
                .andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("raw-exception-secret"));

        verify(leser).les("units.json");
        verifyNoInteractions(writer);
    }

    static Stream<Integer> readerFailures() {
        return Stream.of(400, 404, 503);
    }

    @Test
    void missingTestSetReturnsProblemDetail() throws Exception {
        given(leser.les("units.json")).willReturn(ENHETER);
        given(writer.importer(42L, false, ENHETER)).willThrow(new java.util.NoSuchElementException("raw-testsett"));

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest(false)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Testsettet finnes ikke"))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain("raw-testsett"));

        verify(leser).les("units.json");
        verify(writer).importer(42L, false, ENHETER);
    }

    private static String validRequest(boolean replace) {
        return "{\"filnavn\":\"units.json\",\"testSettId\":42,\"erstattEksisterende\":" + replace + "}";
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableConfigurationProperties(OAuth2ResourceServerProperties.class)
    @Import({SecurityConfig.class, OrgenhetImportController.class})
    static class TestConfiguration {
        @Bean
        OrgenhetImportLeser reader() {
            return mock(OrgenhetImportLeser.class);
        }

        @Bean
        OrgenhetImportWriter writer() {
            return mock(OrgenhetImportWriter.class);
        }
    }
}
