package no.nav.nom.apps.sfintegrasjon.config;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import no.nav.nom.apps.sfintegrasjon.orgenhet.NomProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

import java.time.Instant;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;

@WireMockTest
class RestClientConfigTest {

    private static final String STI = "/nom-api-kall";
    private static final String NOM_API_TOKEN = "dummy-nom-api-token";
    private static final String ZALARIS_CLIENT_ID = "zalaris-client-id";

    private RestClient nomApiAuthorizedRestClient;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        var nomApiRegistrering = ClientRegistration.withRegistrationId("nom-api")
            .clientId("nom-sf-integrasjon")
            .clientSecret("dummy-secret")
            .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
            .tokenUri("https://login.example.com/token")
            .build();
        var registreringer = new InMemoryClientRegistrationRepository(nomApiRegistrering);
        // Ekte InMemoryOAuth2AuthorizedClientService, siden det er den som avviser et tomt principal-navn
        var authorizedClientManager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
            registreringer, new InMemoryOAuth2AuthorizedClientService(registreringer));
        authorizedClientManager.setAuthorizedClientProvider(context -> new OAuth2AuthorizedClient(
            context.getClientRegistration(),
            context.getPrincipal().getName(),
            new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, NOM_API_TOKEN, Instant.now(), Instant.now().plusSeconds(3600))
        ));

        nomApiAuthorizedRestClient = new RestClientConfig(new NomProperties(wm.getHttpBaseUrl()))
            .nomApiAuthorizedRestClient(authorizedClientManager, RestClient.builder());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Kall fra Zalaris med M2M-token uten NAVident gir NOM-API-token i stedet for 500")
    void kallFraZalarisUtenNavidentFaarNomApiToken() {
        var zalaris = zalarisAutentisering();
        assertThat(zalaris.getName()).isNullOrEmpty();
        SecurityContextHolder.getContext().setAuthentication(zalaris);
        stubFor(get(STI).willReturn(ok()));

        nomApiAuthorizedRestClient.get().uri(STI).retrieve().toBodilessEntity();

        verify(getRequestedFor(urlEqualTo(STI)).withHeader("Authorization", equalTo("Bearer " + NOM_API_TOKEN)));
    }

    // Samme konvertering som innkommende kall får i SecurityConfig
    private static Authentication zalarisAutentisering() {
        var securityConfig = new SecurityConfig();
        ReflectionTestUtils.setField(securityConfig, "adminGroupId", "admin-group-id");
        ReflectionTestUtils.setField(securityConfig, "zalarisClientId", ZALARIS_CLIENT_ID);
        var m2mToken = Jwt.withTokenValue("dummy-zalaris-token")
            .header("alg", "RS256")
            .claim("azp", ZALARIS_CLIENT_ID)
            .claim("idtyp", "app")
            .build();
        return securityConfig.customJwtAuthenticationConverter().convert(m2mToken);
    }
}
