package no.nav.nom.apps.testdata.orgenhet;

import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.contract.nom.NomNivaa;
import no.nav.nom.contract.nom.OrgEnhetsType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class OrgenhetImportLeserTest {

    private GcpBucketFileReader bucketFileReader;
    private OrgenhetImportLeser reader;

    @BeforeEach
    void setUp() {
        bucketFileReader = mock(GcpBucketFileReader.class);
        reader = new OrgenhetImportLeser(JsonMapper.builder().build(), bucketFileReader);
    }

    @Test
    void mapsAllFieldsAndReadsAgressoInfoNestedInsideOrgEnhet() {
        String file = "imports/orgunits.json";
        givenFile(file, """
            {
              "data": {"orgEnheter": [
                {"orgEnhet": {
                  "id": "synthetic-unit-1",
                  "navn": "Synthetic unit",
                  "gyldigFom": "2025-01-02",
                  "gyldigTom": "2026-03-04",
                  "orgEnhetsType": "NAV_KONTOR",
                  "nomNivaa": "DRIFTSENHET",
                  "tilgangsenhetId": "synthetic-access-1",
                  "kostnadsstedId": "synthetic-cost-1",
                  "agressoInfo": {
                    "agressoId": "synthetic-agresso-1",
                    "agressoOrgenhetType": "synthetic-agresso-type",
                    "agressoOrgNiv": "synthetic-level-1"
                  }
                }}
              ]}
            }
            """);

        List<OrgenhetState.Data> result = reader.les(file);

        assertThat(result).hasSize(1);
        OrgenhetState.Data data = result.getFirst();
        assertThat(data.sortIdx()).isZero();
        assertThat(data.stateTimestamp()).isNotNull();
        assertThat(data.fid()).startsWith("orgEnhet-");
        assertThat(data.orgenhetId()).isEqualTo("synthetic-unit-1");
        assertThat(data.navn()).isEqualTo("Synthetic unit");
        assertThat(data.gyldigFom()).isEqualTo(LocalDate.of(2025, 1, 2));
        assertThat(data.gyldigTom()).isEqualTo(LocalDate.of(2026, 3, 4));
        assertThat(data.orgenhetsType()).isEqualTo(OrgEnhetsType.NAV_KONTOR);
        assertThat(data.nomNivaa()).isEqualTo(NomNivaa.DRIFTSENHET);
        assertThat(data.uniqueAgressoId()).isEqualTo("synthetic-agresso-1-Synthetic unit-synthetic-level-1");
        assertThat(data.agressoId()).isEqualTo("synthetic-agresso-1");
        assertThat(data.agressoOrgNivaa()).isEqualTo("synthetic-level-1");
        assertThat(data.agressoOrgenhetType()).isEqualTo("synthetic-agresso-type");
        assertThat(data.tilgangsenhetId()).isEqualTo("synthetic-access-1");
        assertThat(data.kostnadsstedId()).isEqualTo("synthetic-cost-1");
        verify(bucketFileReader).les(file);
    }

    @Test
    void preservesDuplicatesAndSharesTimestampWhileGeneratingUniqueFids() {
        givenFile("duplicates.json", """
            {"data":{"orgEnheter":[
              {"orgEnhet":{"id":"same-synthetic-id","navn":"First"}},
              {"orgEnhet":{"id":"same-synthetic-id","navn":"Second"}}
            ]}}
            """);

        List<OrgenhetState.Data> result = reader.les("duplicates.json");

        assertThat(result).hasSize(2).extracting(OrgenhetState.Data::orgenhetId)
            .containsExactly("same-synthetic-id", "same-synthetic-id");
        assertThat(result).extracting(OrgenhetState.Data::stateTimestamp).containsOnly(result.getFirst().stateTimestamp());
        assertThat(result).extracting(OrgenhetState.Data::fid)
            .allMatch(fid -> fid.matches("orgEnhet-[0-9A-HJKMNP-TV-Z]{26}"))
            .doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @MethodSource("optionalAgressoCases")
    void allowsMissingPartialOrBlankAgressoAndNullableName(String payload) {
        givenFile("optional.json", payload);

        OrgenhetState.Data data = reader.les("optional.json").getFirst();

        assertThat(data.uniqueAgressoId()).isNull();
        assertThat(data.gyldigFom()).isNull();
        assertThat(data.gyldigTom()).isNull();
        assertThat(data.orgenhetsType()).isNull();
        assertThat(data.nomNivaa()).isNull();
    }

    static Stream<String> optionalAgressoCases() {
        return Stream.of(
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic-id\"}}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic-id\",\"navn\":\"Synthetic\",\"agressoInfo\":{\"agressoId\":\"only-id\"}}}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic-id\",\"navn\":\"Synthetic\",\"agressoInfo\":{\"agressoId\":\" \",\"agressoOrgNiv\":\"level\"}}}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic-id\",\"agressoInfo\":{\"agressoId\":\"id\",\"agressoOrgNiv\":\"level\"}}}]}}"
        );
    }

    @Test
    void ignoresLeaderDataAndAgressoInfoAtWrongLevel() {
        givenFile("leaders.json", """
            {"data": {
              "orgEnheter": [{"orgEnhet":{"id":"synthetic-unit","navn":"Synthetic unit"},
                "agressoInfo":{"agressoId":"not-a-unit-field"}}],
              "orgEnhetLedere": [{"navident":"synthetic-leader","navn":"Synthetic leader"}]
            }}
            """);

        List<OrgenhetState.Data> result = reader.les("leaders.json");

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().orgenhetId()).isEqualTo("synthetic-unit");
        assertThat(result.getFirst().uniqueAgressoId()).isNull();
        assertThat(result.getFirst().agressoId()).isNull();
    }

    @Test
    void acceptsNestedUnicodeFilename() {
        String file = "imports/øvelse-🧪.JSON";
        givenFile(file, "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic-unit\"}}]}}");

        assertThat(reader.les(file)).hasSize(1);

        verify(bucketFileReader).les(file);
    }

    @ParameterizedTest
    @MethodSource("invalidDocuments")
    void returnsSanitizedBadRequestForInvalidDocuments(String json) {
        givenFile("invalid.json", json);

        assertBadRequest(() -> reader.les("invalid.json"), json);
    }

    static Stream<String> invalidDocuments() {
        return Stream.of(
            "{\"data\":{\"orgEnheter\":[]}}",
            "{}",
            "{\"data\":{}}",
            "{\"data\":{\"orgEnheter\":[{}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":null}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"navn\":\"Synthetic\"}}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\" \"}}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic\",\"gyldigFom\":\"not-a-date\"}}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic\",\"nomNivaa\":\"UNKNOWN_LEVEL\"}}]}}",
            "{\"data\":{\"orgEnheter\":[{\"orgEnhet\":{\"id\":\"synthetic\",\"orgEnhetsType\":\"UNKNOWN_TYPE\"}}]}}",
            "{} {}",
            "{\"synthetic-secret\":"
        );
    }

    private void givenFile(String filename, String json) {
        given(bucketFileReader.les(filename)).willReturn(json.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertBadRequest(Runnable action, String secret) {
        assertThatThrownBy(action::run)
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(throwable -> {
                ResponseStatusException exception = (ResponseStatusException) throwable;
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(exception.getCause()).isNull();
                assertThat(exception.getReason()).isEqualTo("Importfilen er ugyldig eller inneholder ingen enheter");
                if (secret != null) {
                    assertThat(exception.getMessage()).doesNotContain(secret);
                }
            });
    }

}
