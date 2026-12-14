package no.nav.nom.apps.testdata.ressurs;

import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.contract.nom.IdentType;
import no.nav.nom.contract.nom.Sektor;
import no.nav.nom.contract.nom.TelefonType;
import no.nav.nom.contract.nom.Tilknytningtype;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class RessursImportLeserTest {
    private GcpBucketFileReader bucketFileReader;
    private RessursImportLeser reader;

    @BeforeEach
    void setUp() {
        bucketFileReader = mock(GcpBucketFileReader.class);
        reader = new RessursImportLeser(JsonMapper.builder().build(), bucketFileReader);
    }

    @Test
    void mapsSupportedFieldsAndSharesImportTimestamp() {
        givenFile("imports/resources.json", """
            {"data":{"ressurser":[
              {"code":"OK","id":"synthetic-resource-1","ressurs":{
                "personident":"010190*****","navident":"X990001","fornavn":"Syntetisk","mellomnavn":"Mellom",
                "etternavn":"Bruker","gjeldendeSektor":"NAV_STATLIG","identType":"STANDARD",
                "startdato":"2020-01-02","sluttdato":"2030-03-04","primaryTelefon":"90000000",
                "telefon":[{"nummer":"90000001","type":"PRIVAT_TELEFON"}],
                "primaryFysiskBrukersted":"0001","additionalFysiskeBrukerstederNummer":["0001","0002"],
                "gjeldendeTilknytningtype":"FAST","epost":"ignored@example.test",
                "orgTilknytninger":[{"orgEnhet":{"id":"ignored"}}]
              }},
              {"code":"OK","id":"synthetic-resource-2","ressurs":{
                "personident":"020290*****","navident":"X990002","fornavn":"Andre","etternavn":"Test"
              }}
            ]}}
            """);

        RessursImportLeser.Resultat result = reader.les("imports/resources.json");

        assertThat(result.antallRaderIFil()).isEqualTo(2);
        assertThat(result.antallHoppetOver()).isZero();
        assertThat(result.ressurser()).hasSize(2);
        assertThat(result.ressurser()).extracting(RessursState.Data::stateTimestamp)
            .containsOnly(result.ressurser().getFirst().stateTimestamp());
        RessursState.Data data = result.ressurser().getFirst();
        assertThat(data.sortIdx()).isZero();
        assertThat(data.fid()).isEqualTo("synthetic-resource-1");
        assertThat(data.personident()).isEqualTo("010190*****");
        assertThat(data.navident()).isEqualTo("X990001");
        assertThat(data.sektor()).isEqualTo(Sektor.NAV_STATLIG);
        assertThat(data.fornavn()).isEqualTo("Syntetisk");
        assertThat(data.mellomnavn()).isEqualTo("Mellom");
        assertThat(data.etternavn()).isEqualTo("Bruker");
        assertThat(data.jobbtelefonNummer()).isEqualTo("90000001");
        assertThat(data.jobbtelefonType()).isEqualTo(TelefonType.PRIVAT_TELEFON);
        assertThat(data.primaryTelefonnummer()).isEqualTo("90000000");
        assertThat(data.startdato()).isEqualTo(LocalDate.of(2020, 1, 2));
        assertThat(data.sluttdato()).isEqualTo(LocalDate.of(2030, 3, 4));
        assertThat(data.primaryFysiskBrukersted()).isEqualTo("0001");
        assertThat(data.fysiskeBrukersteder()).containsExactly("0001", "0002");
        assertThat(data.identType()).isEqualTo(IdentType.STANDARD);
        assertThat(data.tilknytningtype()).isEqualTo(Tilknytningtype.FAST);
    }

    @Test
    void skipsRowsWithNonOkCodeOrMissingRequiredFields() {
        givenFile("partial.json", """
            {"data":{"ressurser":[
              {"code":"ERROR","id":"failed","ressurs":{"personident":"010190*****","navident":"T1","fornavn":"A","etternavn":"B"}},
              {"code":"OK","id":"missing-personident","ressurs":{"navident":"T2","fornavn":"A","etternavn":"B"}},
              {"code":"OK","id":"valid","ressurs":{"personident":"020290*****","navident":"T3","fornavn":"A","etternavn":"B"}}
            ]}}
            """);

        RessursImportLeser.Resultat result = reader.les("partial.json");

        assertThat(result.antallRaderIFil()).isEqualTo(3);
        assertThat(result.antallHoppetOver()).isEqualTo(2);
        assertThat(result.ressurser()).extracting(RessursState.Data::fid).containsExactly("valid");
    }

    @ParameterizedTest
    @MethodSource("invalidDocuments")
    void invalidDocumentsReturnSanitizedBadRequest(String json) {
        givenFile("invalid.json", json);

        assertThatThrownBy(() -> reader.les("invalid.json"))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(exception -> {
                var statusException = (ResponseStatusException) exception;
                assertThat(statusException.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(statusException.getCause()).isNull();
                assertThat(statusException.getMessage()).doesNotContain(json);
                assertThat(statusException.getReason())
                    .isEqualTo("Importfilen er ugyldig eller inneholder ingen ressurser");
            });
    }

    static Stream<String> invalidDocuments() {
        return Stream.of(
            "{}",
            "{\"data\":{}}",
            "{\"data\":{\"ressurser\":[]}}",
            "{} {}",
            "{\"secret\":"
        );
    }

    private void givenFile(String filename, String json) {
        given(bucketFileReader.les(filename)).willReturn(json.getBytes(StandardCharsets.UTF_8));
    }
}
