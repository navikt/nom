package no.nav.nom.apps.sfintegrasjon.config;

import no.nav.nom.apps.sfintegrasjon.orgenhet.NomProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    // nom-api bruker client_credentials, så tokenet er appens eget og skal ikke knyttes til den som kaller inn.
    // Innkommende M2M-tokens (f.eks. Zalaris) mangler NAVident og gir tomt principal-navn, som InMemoryOAuth2AuthorizedClientService avviser.
    private static final Authentication APP_PRINCIPAL = new AnonymousAuthenticationToken(
        "nom-sf-integrasjon", "nom-sf-integrasjon", AuthorityUtils.createAuthorityList("ROLE_APP"));

    private final NomProperties nomProperties;

    public RestClientConfig(NomProperties nomProperties) {
        this.nomProperties = nomProperties;
    }

    @Bean
    public RestClient nomApiAuthorizedRestClient(OAuth2AuthorizedClientManager authorizedClientManager, RestClient.Builder builder) {
        OAuth2ClientHttpRequestInterceptor oauth2Interceptor = new OAuth2ClientHttpRequestInterceptor(authorizedClientManager);
        oauth2Interceptor.setClientRegistrationIdResolver(_ -> "nom-api");
        oauth2Interceptor.setPrincipalResolver(_ -> APP_PRINCIPAL);

        return builder
            .baseUrl(nomProperties.baseUrl())
            .requestInterceptor(oauth2Interceptor)
            .build();
    }
}
