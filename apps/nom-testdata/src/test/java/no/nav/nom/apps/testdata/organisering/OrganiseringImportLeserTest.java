package no.nav.nom.apps.testdata.organisering;

import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class OrganiseringImportLeserTest {
    private GcpBucketFileReader bucketFileReader;
    private OrganiseringImportLeser reader;

    @BeforeEach
    void setUp() {
        bucketFileReader = mock(GcpBucketFileReader.class);
        reader = new OrganiseringImportLeser(JsonMapper.builder().build(), bucketFileReader);
    }

    @Test
    void mapsOneRowPerParentAndIgnoresLeaders() {
        givenFile("organisation.json", """
            {"data":{"orgEnheter":[{"orgEnhet":{
              "id":"unit-1","navn":"Child unit",
              "ledere":[{"ressurs":{"navident":"X990000"}}],
              "overEnhet":[
                {"orgEnhet":{"id":"parent-1","navn":"First parent"},"gyldigFom":"2025-01-01","gyldigTom":"2025-06-30"},
                {"orgEnhet":{"id":"parent-2","navn":"Second parent"},"gyldigFom":"2025-07-01","gyldigTom":null}
              ]
            }}]}}
            """);

        var result = reader.les("organisation.json");

        assertThat(result.antallRaderIFil()).isEqualTo(2);
        assertThat(result.antallHoppetOver()).isZero();
        assertThat(result.organiseringer()).extracting(OrganiseringState.Data::idOver)
            .containsExactly("parent-1", "parent-2");
        assertThat(result.organiseringer()).allSatisfy(data -> {
            assertThat(data.fid()).startsWith("organisering-");
            assertThat(data.organiseringId()).isEqualTo("unit-1");
            assertThat(data.navn()).isEqualTo("Child unit");
        });
        assertThat(result.toString()).doesNotContain("X990000");
    }

    @Test
    void mapsPeriodDatesFromOverUnitRelation() {
        givenFile("organisation.json", """
            {"data":{"orgEnheter":[{"orgEnhet":{"id":"vy600u","navn":"Kontroll Øst","overEnhet":[
              {"gyldigFom":"2024-03-08","gyldigTom":null,"orgEnhet":{"id":"he965h","navn":"Kontroll Øst"}}
            ]}}]}}
            """);

        var result = reader.les("organisation.json");

        assertThat(result.organiseringer()).singleElement().satisfies(data -> {
            assertThat(data.gyldigFom()).hasToString("2024-03-08");
            assertThat(data.gyldigTom()).isNull();
            assertThat(data.idOver()).isEqualTo("he965h");
        });
    }

    @Test
    void skipsInvalidIdsSelfRelationAndInvalidPeriod() {
        givenFile("organisation.json", """
            {"data":{"orgEnheter":[{"orgEnhet":{"id":"unit-1","navn":"Child unit","overEnhet":[
              {"orgEnhet":{"id":"unit-1","navn":"Self"},"gyldigFom":"2025-01-01"},
              {"orgEnhet":{"id":"parent-1","navn":"Parent"},"gyldigFom":"2025-07-01","gyldigTom":"2025-01-01"},
              {"orgEnhet":{"id":"parent-2"},"gyldigFom":"2025-01-01"}
            ]}}]}}
            """);

        var result = reader.les("organisation.json");

        assertThat(result.antallRaderIFil()).isEqualTo(3);
        assertThat(result.antallHoppetOver()).isEqualTo(3);
        assertThat(result.organiseringer()).isEmpty();
    }

    private void givenFile(String filename, String json) {
        given(bucketFileReader.les(filename)).willReturn(json.getBytes(StandardCharsets.UTF_8));
    }
}
