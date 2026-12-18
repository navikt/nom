package no.nav.nom.apps.sfintegrasjon.graphql;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

import static java.util.Objects.isNull;

@Slf4j
@Service
@RequiredArgsConstructor
public class NomGraphQLClient {

    private final RestClient nomApiAuthorizedRestClient;

    public List<GraphQlResponse.RessursResultat> getNomRessursStatligeEposter() {
        String query =
            """
            query AlleEposterOgTelefoner {
              ressurser (filter:  {
                 periodiskUtvalg: AKTIVE gjeldendeSektorSelection: STATLIG
              }) {
                ressurs {
                  navident
                  telefon {
                    type
                    nummer
                  }
                  epost
                }
              }
            }
            """;
        GraphQlResponse body;
        try {
            body = nomApiAuthorizedRestClient.post()
                .uri("/graphql")
                .body(Map.of("query", query))
                .contentType(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(GraphQlResponse.class);

            if (isNull(body)) {
                throw new RestClientException("Query AlleEposterOgTelefoner feilet");
            }
            if (isNull(body.data())) {
                throw new GraphQLNoDataException("Query AlleEposterOgTelefoner kom tilbake uten noe data");
            }
        } catch (Exception e) {
            log.error("Kall mot NOM GraphQL feilet: {}", e.getMessage(), e);
            throw e;
        }
        return body.data().ressurser();
    }
}
