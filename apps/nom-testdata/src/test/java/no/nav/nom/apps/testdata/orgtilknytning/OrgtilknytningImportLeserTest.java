package no.nav.nom.apps.testdata.orgtilknytning;

import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.contract.nom.Sektor;
import no.nav.nom.contract.nom.Tilknytningtype;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class OrgtilknytningImportLeserTest {
    private GcpBucketFileReader bucketFileReader;
    private OrgtilknytningImportLeser reader;

    @BeforeEach
    void setUp() {
        bucketFileReader = mock(GcpBucketFileReader.class);
        reader = new OrgtilknytningImportLeser(JsonMapper.builder().build(), bucketFileReader);
    }

    @Test
    void mapsSupportedFieldsAndIgnoresResourceAndOrganizationNames() {
        givenFile("import.json", """
            {"data":{"ressurser":[{"code":"OK","id":"T100","ressurs":{
              "navident":"T100","fornavn":"Private","etternavn":"Name","epost":"private@example.test",
              "orgTilknytninger":[{
                "orgEnhet":{"id":"org-1","navn":"Private organization"},
                "gyldigFom":"2026-01-01","gyldigTom":"2026-12-31","erDagligOppfolging":true,
                "sektor":"NAV_STATLIG","tilknytningType":"FAST","primaryFysiskBrukersted":"0001",
                "additionalFysiskeBrukerstederNummer":["0002"]
              }]
            }}]}}
            """);

        var result = reader.les("import.json");

        assertThat(result.antallRaderIFil()).isEqualTo(1);
        assertThat(result.antallHoppetOver()).isZero();
        assertThat(result.orgtilknytninger()).singleElement().satisfies(data -> {
            assertThat(data.fid()).isEqualTo("T100");
            assertThat(data.navident()).isEqualTo("T100");
            assertThat(data.orgEnhetId()).isEqualTo("org-1");
            assertThat(data.gyldigFom()).hasToString("2026-01-01");
            assertThat(data.gyldigTom()).hasToString("2026-12-31");
            assertThat(data.erDagligOppfolging()).isTrue();
            assertThat(data.sektor()).isEqualTo(Sektor.NAV_STATLIG);
            assertThat(data.orgtilknytningType()).isEqualTo(Tilknytningtype.FAST);
            assertThat(data.primaryFysiskBrukerstedNummer()).isEqualTo("0001");
            assertThat(data.additionalFysiskeBrukerstederNummer()).containsExactly("0002");
        });
        assertThat(result.toString()).doesNotContain("Private", "private@example.test");
    }

    @Test
    void skipsInvalidEntriesAndCountsEveryOrgAssociation() {
        givenFile("import.json", """
            {"data":{"ressurser":[
              {"code":"OK","id":"T1","ressurs":{"navident":"T1","orgTilknytninger":[
                {"orgEnhet":{"id":"org-1"}}, {"orgEnhet":{}}
              ]}},
              {"code":"ERROR","id":"T2","ressurs":{"navident":"T2","orgTilknytninger":[
                {"orgEnhet":{"id":"org-2"}}
              ]}}
            ]}}
            """);

        var result = reader.les("import.json");

        assertThat(result.orgtilknytninger()).hasSize(1);
        assertThat(result.antallRaderIFil()).isEqualTo(3);
        assertThat(result.antallHoppetOver()).isEqualTo(2);
    }

    @ParameterizedTest
    @MethodSource("invalidDocuments")
    void rejectsInvalidDocuments(String json) {
        givenFile("invalid.json", json);

        assertThatThrownBy(() -> reader.les("invalid.json"))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode().value())
                .isEqualTo(400));
    }

    static Stream<String> invalidDocuments() {
        return Stream.of("{}", "{\"data\":{}}", "{\"data\":{\"ressurser\":[]}}", "{} {}",
            "{\"secret\":");
    }

    private void givenFile(String filename, String json) {
        given(bucketFileReader.les(filename)).willReturn(json.getBytes(StandardCharsets.UTF_8));
    }
}
