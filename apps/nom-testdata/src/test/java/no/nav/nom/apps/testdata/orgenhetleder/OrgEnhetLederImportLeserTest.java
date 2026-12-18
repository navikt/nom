package no.nav.nom.apps.testdata.orgenhetleder;

import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class OrgEnhetLederImportLeserTest {
    private GcpBucketFileReader bucketFileReader;
    private OrgEnhetLederImportLeser reader;

    @BeforeEach
    void setUp() {
        bucketFileReader = mock(GcpBucketFileReader.class);
        reader = new OrgEnhetLederImportLeser(JsonMapper.builder().build(), bucketFileReader);
    }

    @Test
    void mapsLeadersAndIgnoresOtherResourceFields() {
        givenFile("leaders.json", """
            {"data":{"orgEnheter":[{"orgEnhet":{"id":"unit-1","ledere":[
              {"gyldigFom":"2025-01-01","gyldigTom":null,"ressurs":{"navident":"X990000","fornavn":"Private"}},
              {"gyldigFom":"2025-02-01","gyldigTom":"2025-12-31","ressurs":{"navident":"X990001"}}
            ]}}]}}
            """);

        var result = reader.les("leaders.json");

        assertThat(result.antallRaderIFil()).isEqualTo(2);
        assertThat(result.antallHoppetOver()).isZero();
        assertThat(result.ledere()).extracting(OrgEnhetLederState.Data::navident)
            .containsExactly("X990000", "X990001");
        assertThat(result.ledere()).allSatisfy(data -> {
            assertThat(data.fid()).startsWith("orgenhet-leder-");
            assertThat(data.orgEnhetId()).isEqualTo("unit-1");
            assertThat(data.stateSistEndretAv()).isNull();
        });
        assertThat(result.toString()).doesNotContain("Private");
    }

    @Test
    void skipsMissingIdsAndInvalidPeriods() {
        givenFile("leaders.json", """
            {"data":{"orgEnheter":[
              {"orgEnhet":{"id":"unit-1","ledere":[
                {"gyldigFom":"2025-01-01","ressurs":{}},
                {"gyldigFom":"2025-02-01","gyldigTom":"2025-01-01","ressurs":{"navident":"X990000"}}
              ]}},
              {"orgEnhet":{"ledere":[{"ressurs":{"navident":"X990001"}}]}}
            ]}}
            """);

        var result = reader.les("leaders.json");

        assertThat(result.antallRaderIFil()).isEqualTo(3);
        assertThat(result.antallHoppetOver()).isEqualTo(3);
        assertThat(result.ledere()).isEmpty();
    }

    private void givenFile(String filename, String json) {
        given(bucketFileReader.les(filename)).willReturn(json.getBytes(StandardCharsets.UTF_8));
    }
}
