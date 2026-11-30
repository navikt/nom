package no.nav.nom.apps.sfintegrasjon.graphql;

import com.opencsv.CSVReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NomGraphQLCsvTest {

    private MockRestServiceServer server;
    private GraphQLService graphQLService;
    private NomGraphQLController controller;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder().baseUrl("http://nom-api");
        server = MockRestServiceServer.bindTo(builder).build();
        graphQLService = new GraphQLService(new NomGraphQLClient(builder.build()));
        controller = new NomGraphQLController(graphQLService);
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    @DisplayName("Lager CSV med arbeidstelefon og e-post, med headere for nedlasting")
    void lagerCsvMedArbeidstelefonOgEpost() throws Exception {
        expectGraphQlRequest().andRespond(withSuccess("""
            {
              "data": {
                "ressurser": [{
                  "ressurs": {
                    "navident": "A000001",
                    "telefon": [
                      {"type": "PRIVAT_TELEFON", "nummer": "00000001"},
                      {"type": "NAV_TJENESTE_TELEFON", "nummer": "00000002"}
                    ],
                    "epost": "ansatt1@example.invalid"
                  }
                }]
              },
              "errors": []
            }
            """, MediaType.APPLICATION_JSON));

        var response = controller.downloadPhoneAndEmail();

        assertThat(response.getHeaders().getContentType())
            .isEqualTo(MediaType.parseMediaType("text/csv; charset=UTF-8"));
        assertThat(response.getHeaders().getContentDisposition().getType()).isEqualTo("attachment");
        assertThat(response.getHeaders().getContentDisposition().getFilename())
            .isEqualTo("nom-ansatte-epost-og-telefon.csv");
        assertThat(readCsvRows(Objects.requireNonNull(response.getBody())))
            .containsExactly(List.of("A000001", "00000002", "NAV_TJENESTE_TELEFON", "ansatt1@example.invalid"));
    }

    @Test
    @DisplayName("Beholder ansatte med manglende kontaktdata og delvise GraphQL-feil")
    void beholderAnsatteMedManglendeKontaktdata() throws Exception {
        expectGraphQlRequest().andRespond(withSuccess("""
            {
              "data": {
                "ressurser": [
                  {
                    "ressurs": {
                      "navident": "A000002",
                      "telefon": [],
                      "epost": "ansatt2@example.invalid"
                    }
                  },
                  {
                    "ressurs": {
                      "navident": "A000003",
                      "telefon": [null, {"type": "PRIVAT_TELEFON", "nummer": "00000003"}],
                      "epost": null
                    }
                  },
                  {
                    "ressurs": {
                      "navident": "A000004",
                      "telefon": [{"type": "NAV_KONTOR_TELEFON", "nummer": "00000004"}],
                      "epost": null
                    }
                  }
                ]
              },
              "errors": [{
                "message": "AD-profil ikke funnet",
                "extensions": {"code": "not_found"}
              }]
            }
            """, MediaType.APPLICATION_JSON));

        assertThat(readCsvRows(graphQLService.buildCsvOfRessurs())).containsExactly(
            List.of("A000002", "", "", "ansatt2@example.invalid"),
            List.of("A000003", "", "", ""),
            List.of("A000004", "00000004", "NAV_KONTOR_TELEFON", "")
        );
    }

    @Test
    @DisplayName("Tom HTTP-respons stopper uttrekket i stedet for å gi en tom CSV")
    void tomHttpResponsStopperUttrekket() {
        expectGraphQlRequest().andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThatThrownBy(graphQLService::buildCsvOfRessurs)
            .isInstanceOf(RestClientException.class);
    }

    @Test
    @DisplayName("GraphQL-respons uten data stopper uttrekket")
    void manglendeDataStopperUttrekket() {
        expectGraphQlRequest().andRespond(withSuccess("""
            {"data": null, "errors": [{"message": "Query feilet"}]}
            """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(graphQLService::buildCsvOfRessurs)
            .isInstanceOf(GraphQLNoDataException.class);
    }

    @Test
    @DisplayName("HTTP-serverfeil fra NOM kastes videre")
    void serverfeilKastesVidere() {
        expectGraphQlRequest().andRespond(withServerError());

        assertThatThrownBy(graphQLService::buildCsvOfRessurs)
            .isInstanceOf(HttpServerErrorException.class);
    }

    private ResponseActions expectGraphQlRequest() {
        return server.expect(requestTo("http://nom-api/graphql"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.query", allOf(
                containsString("periodiskUtvalg: AKTIVE"),
                containsString("gjeldendeSektorSelection: STATLIG"),
                containsString("navident"),
                containsString("telefon"),
                containsString("epost")
            )));
    }

    private List<List<String>> readCsvRows(StreamingResponseBody body) throws Exception {
        var output = new ByteArrayOutputStream();
        body.writeTo(output);

        try (var reader = new CSVReader(new StringReader(output.toString(StandardCharsets.UTF_8)))) {
            var lines = reader.readAll();
            assertThat(lines).isNotEmpty();
            var columns = Arrays.stream(lines.getFirst())
                .map(column -> column.toLowerCase(Locale.ROOT))
                .toList();
            assertThat(columns).containsExactlyInAnyOrder("navident", "telefonnummer", "telefontype", "epost");

            return lines.stream().skip(1)
                .map(line -> List.of(
                    line[columns.indexOf("navident")],
                    line[columns.indexOf("telefonnummer")],
                    line[columns.indexOf("telefontype")],
                    line[columns.indexOf("epost")]
                ))
                .toList();
        }
    }
}
