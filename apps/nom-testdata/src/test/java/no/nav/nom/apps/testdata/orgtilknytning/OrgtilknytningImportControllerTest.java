package no.nav.nom.apps.testdata.orgtilknytning;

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
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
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

@SpringJUnitWebConfig(OrgtilknytningImportControllerTest.TestConfiguration.class)
@ContextConfiguration(initializers = MockOAuth2ServerInitializer.class)
@TestPropertySource(properties = {
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=${mock-oauth2-server.baseUrl}/test-issuer",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=${mock-oauth2-server.baseUrl}/test-issuer/jwks",
    "spring.security.oauth2.resourceserver.jwt.audiences=testdata-client",
    "nom.security.admin-group-id=9e0e2958-df7a-4376-83f3-9bcbec1f2650"
})
class OrgtilknytningImportControllerTest {
    private static final String PATH = "/api/admin/orgtilknytninger/import";
    private static final OrgtilknytningImportLeser.Resultat LEST =
        new OrgtilknytningImportLeser.Resultat(List.of(), 1, 2);

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private OrgtilknytningImportLeser leser;
    @Autowired
    private OrgtilknytningImportWriter writer;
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
    void importsAndReturnsSanitizedCounts() throws Exception {
        var resultat = new OrgtilknytningImportWriter.Resultat(4, 2, 2, 7);
        given(leser.les("relations.json")).willReturn(LEST);
        given(writer.importer(42L, true, LEST)).willReturn(resultat);

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON).content(validRequest(true)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.antallOrgtilknytningerIFil").value(4))
            .andExpect(jsonPath("$.antallOpprettet").value(2))
            .andExpect(jsonPath("$.antallHoppetOver").value(2))
            .andExpect(jsonPath("$.antallTotalt").value(7));

        verify(writer).importer(42L, true, LEST);
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void rejectsInvalidRequestWithoutImport(String request) throws Exception {
        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON).content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(leser, writer);
    }

    static Stream<String> invalidRequests() {
        return Stream.of(
            "{\"filnavn\":\"relations.json\",\"erstattEksisterende\":false}",
            "{\"filnavn\":\"relations.json\",\"testSettId\":0,\"erstattEksisterende\":false}",
            "{\"filnavn\":\" \",\"testSettId\":42,\"erstattEksisterende\":false}",
            "{\"filnavn\":\"relations.json\",\"testSettId\":42}",
            "{\"filnavn\":\"relations.json\",\"testSettId\":42,\"erstattEksisterende\":null}"
        );
    }

    @Test
    void readerFailureIsSanitized() throws Exception {
        given(leser.les("relations.json")).willThrow(new ResponseStatusException(
            org.springframework.http.HttpStatus.NOT_FOUND, "private-navident private-name"));

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON).content(validRequest(false)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Importfilen finnes ikke"))
            .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                .doesNotContain("private-navident", "private-name"));
        verifyNoInteractions(writer);
    }

    @Test
    void unexpectedFailureIsSanitized() throws Exception {
        given(leser.les("relations.json")).willReturn(LEST);
        given(writer.importer(42L, false, LEST)).willThrow(new IllegalStateException("private-name private-path"));

        mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, tokens.adminBearerToken())
                .contentType(MediaType.APPLICATION_JSON).content(validRequest(false)))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.detail").value("Importen kunne ikke fullføres"))
            .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                .doesNotContain("private-name", "private-path"));
    }

    private static String validRequest(boolean replace) {
        return "{\"filnavn\":\"relations.json\",\"testSettId\":42,\"erstattEksisterende\":" + replace + "}";
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @EnableConfigurationProperties(OAuth2ResourceServerProperties.class)
    @Import({SecurityConfig.class, OrgtilknytningImportController.class})
    static class TestConfiguration {
        @Bean
        OrgtilknytningImportLeser reader() {
            return mock(OrgtilknytningImportLeser.class);
        }

        @Bean
        OrgtilknytningImportWriter writer() {
            return mock(OrgtilknytningImportWriter.class);
        }
    }
}
