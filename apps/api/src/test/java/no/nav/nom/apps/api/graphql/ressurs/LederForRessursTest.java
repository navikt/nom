package no.nav.nom.apps.api.graphql.ressurs;

import no.nav.nom.apps.api.common.OrgEnhetStateBuilder;
import no.nav.nom.apps.api.common.RessursStateBuilder;
import no.nav.nom.apps.api.graphql.GraphQlTestBase;
import no.nav.nom.contract.nom.state.OrgEnhetLederState;
import no.nav.nom.contract.nom.state.OrganiseringState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;

import static no.nav.nom.apps.api.common.TestData.orgtilknytningState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles({"GraphQLTest","localgql"})
@GraphQlTest
@DisplayName("GraphQL.HentLederForRessursFlereNivaer")
public class LederForRessursTest extends GraphQlTestBase {

    public void resetState(
    ) {
        orgEnhetLederStateRepository.clear();
        orgEnhetStateRepository.clear();
        orgtilknytningStateRepository.clear();
        ressursStateRepository.clear();
    }

    @Test
    @DisplayName("Hente leder gjennom flere nivåer for ressurs som er leder av sin enhet ")
    void hente_leder_gjennom_flere_nivaaer_for_ressurs_som_leder_enhet() {
        resetState(); // workaround da testene per nå kan påvirke hverandre (pga samme navident i bruk?)
        final String lederEnhetId = "idLederEnhet";
        final String lederEnhetNavn = "Leder sin enhet";
        final String lederEnhetNiva = "ORGNIV2";

        var ressurs = new RessursStateBuilder(1).navident("testNavIdent1").build();
        var leder = new RessursStateBuilder(1).personident("01011012345").build();

        ressursStateRepository.update(ressurs);
        ressursStateRepository.update(leder);

        var orgenhet = new OrgEnhetStateBuilder(1).id("ID_1").agressoId("testId2").agressoOrgNivaa("ORGENHET").build();
        var ledersEnhet = new OrgEnhetStateBuilder(1).id(lederEnhetId).navn(lederEnhetNavn).agressoOrgNivaa(lederEnhetNiva).lederFid(leder.fid()).build();

        orgEnhetStateRepository.update(orgenhet);
        orgEnhetStateRepository.update(ledersEnhet);

        orgtilknytningStateRepository.update(
            "FID_1",
            orgtilknytningState().toBuilder()
                .fid("FID_1")
                .navident(ressurs.navident())
                .orgEnhetId(orgenhet.id()).build()
        );

        var lederState = OrgEnhetLederState.builder().fid("??").orgEnhetId(orgenhet.id()).navident(leder.navident()).startdato(LocalDate.now().minusYears(1)).build();
        orgEnhetLederStateRepository.update(lederState.fid(),lederState);

        final var response = gqlUtil.postForResource("ressurs/leder_over_rekursivt.graphql");

        final var ledere = response.path("ressurs.ledere").entity(JsonNode.class).get();
        assertEquals(1, ledere.size());

        // Navident til leder på første nivå der ressurs ikke selv er leder skal returneres
        assertEquals(leder.navident(), ledere.get(0).get("ressurs").get("navident").textValue());

        // Sjekk at personnummer er sladdet ut.
        assertTrue(ledere.get(0).get("ressurs").get("personident").textValue().endsWith("*****"));
    }


    @Test
    @DisplayName("Hente leder gjennom flere nivåer for ressurs som er leder av sin enhet, styr ressursLeder dato innenfor OT dato ")
    void hente_leder_gjennom_flere_nivaaer_for_ressurs_som_leder_enhet_styr_dato_i_ressursLeder_info_innenfor_ot_dato() {
        resetState(); // workaround da testene per nå kan påvirke hverandre (pga samme navident i bruk?)

        var ressurs = new RessursStateBuilder(1).navident("testNavIdent1").build();
        var leder1 = new RessursStateBuilder(1).navident("leder1").personident("01011000000").build();
        var leder2 = new RessursStateBuilder(1).navident("leder2").personident("01011011111").build();

        ressursStateRepository.update(ressurs);
        ressursStateRepository.update(leder1);
        ressursStateRepository.update(leder2);

        var orgenhet = new OrgEnhetStateBuilder(1).id("ID_1").agressoId("testId2").agressoOrgNivaa("ORGENHET").build();
        var ledersLederEnhet = new OrgEnhetStateBuilder(1).id("idLederEnhet").navn("Leder sin enhet").agressoOrgNivaa("ORGNIV2").lederFid(leder2.fid()).build();

        orgEnhetStateRepository.update(orgenhet);
        orgEnhetStateRepository.update(ledersLederEnhet);

        organiseringStateRepository.update(new OrganiseringState("FID_1", orgenhet.id(), orgenhet.navn(), ledersLederEnhet.id(), ledersLederEnhet.navn(), LocalDate.now().minusYears(1), null));

        var ot = orgtilknytningState().toBuilder()
            .fid("FID_1")
            .navident(ressurs.navident())
            .orgEnhetId(orgenhet.id())
            .gyldigFom(LocalDate.now().minusMonths(1))
            .gyldigTom(LocalDate.now().plusMonths(1))
            .build();
        orgtilknytningStateRepository.update(ot.fid(), ot);

        var lederStateSegSelv = OrgEnhetLederState.builder().fid("LEDER_FID_1").orgEnhetId(orgenhet.id()).navident(ressurs.navident()).startdato(LocalDate.now().minusYears(1)).sluttdato(LocalDate.now().minusDays(16)).build();
        var lederslederState =   OrgEnhetLederState.builder().fid("LEDER_FID_2").orgEnhetId(ledersLederEnhet.id()).navident(leder1.navident()).startdato(LocalDate.now().minusYears(1)).sluttdato(null).build();
        var lederState2 =       OrgEnhetLederState.builder().fid("LEDER_FID_3").orgEnhetId(orgenhet.id()).navident(leder2.navident()).startdato(LocalDate.now().minusDays(15)).sluttdato(null).build();
        orgEnhetLederStateRepository.update(lederStateSegSelv.fid(),lederStateSegSelv);
        orgEnhetLederStateRepository.update(lederslederState.fid(),lederslederState);
        orgEnhetLederStateRepository.update(lederState2.fid(),lederState2);

        final var response = gqlUtil.postForResource("ressurs/ledere_over_rekursivt.graphql");

        final var ledere = response.path("ressurs.ledere").entity(JsonNode.class).get();
        assertEquals(2, ledere.size());

        // Navident til leder på første nivå der ressurs ikke selv er leder skal returneres
        assertEquals(leder1.navident(),             ledere.get(0).get("ressurs").get("navident").textValue());
        assertEquals(ot.gyldigFom(),                LocalDate.parse(ledere.get(0).get("gyldigFom").textValue()));
        assertEquals(lederStateSegSelv.sluttdato(), LocalDate.parse(ledere.get(0).get("gyldigTom").textValue()));
        assertEquals(ledersLederEnhet.id(),         ledere.get(0).get("orgEnhet").get("id").textValue());

        assertEquals(leder2.navident(),             ledere.get(1).get("ressurs").get("navident").textValue());
        assertEquals(lederState2.startdato(),       LocalDate.parse(ledere.get(1).get("gyldigFom").textValue()));
        assertEquals(ot.gyldigTom(),                LocalDate.parse(ledere.get(1).get("gyldigTom").textValue()));
        assertEquals(orgenhet.id(),                 ledere.get(1).get("orgEnhet").get("id").textValue());
    }

    @Test
    @DisplayName("Hente leder gjennom flere nivåer for ressurs som er leder av sin enhet, styr ressursLeder dato innenfor OT dato - ett ekstra nivå")
    void hente_leder_gjennom_flere_nivaaer_for_ressurs_som_leder_enhet_styr_dato_i_ressursLeder_info_innenfor_ot_dato_ekstra_nivaa() {
        resetState(); // workaround da testene per nå kan påvirke hverandre (pga samme navident i bruk?)

        var ressurs = new RessursStateBuilder(1).navident("testNavIdent1").build();
        var leder1 = new RessursStateBuilder(1).navident("leder1").personident("01011000000").build();
        var leder2 = new RessursStateBuilder(1).navident("leder2").personident("01011011111").build();

        ressursStateRepository.update(ressurs);
        ressursStateRepository.update(leder1);
        ressursStateRepository.update(leder2);

        var orgenhet = new OrgEnhetStateBuilder(1).id("ID_1").agressoId("testId2").agressoOrgNivaa("ORGENHET").build();
        var ledersLederEnhet = new OrgEnhetStateBuilder(1).id("idLederEnhet").navn("Leder sin enhet").agressoOrgNivaa("ORGNIV3").lederFid(leder2.fid()).build();
        var ledersLedersLederEnhet = new OrgEnhetStateBuilder(1).id("idLederLedersEnhet").navn("Leder sin leders enhet").agressoOrgNivaa("ORGNIV2").lederFid(leder2.fid()).build();

        orgEnhetStateRepository.update(orgenhet);
        orgEnhetStateRepository.update(ledersLederEnhet);
        orgEnhetStateRepository.update(ledersLedersLederEnhet);

        organiseringStateRepository.update(new OrganiseringState("FID_1", orgenhet.id(), orgenhet.navn(), ledersLederEnhet.id(), ledersLederEnhet.navn(), LocalDate.now().minusYears(1), null));
        organiseringStateRepository.update(new OrganiseringState("FID_2", ledersLederEnhet.id(), ledersLederEnhet.navn(), ledersLedersLederEnhet.id(), ledersLedersLederEnhet.navn(), LocalDate.now().minusYears(1), null));

        var ot = orgtilknytningState().toBuilder()
            .fid("FID_1")
            .navident(ressurs.navident())
            .orgEnhetId(orgenhet.id())
            .gyldigFom(LocalDate.now().minusMonths(1))
            .gyldigTom(LocalDate.now().plusMonths(1))
            .build();
        orgtilknytningStateRepository.update(ot.fid(), ot);

        var lederStateSegSelv = OrgEnhetLederState.builder().fid("LEDER_FID_1").orgEnhetId(orgenhet.id()).navident(ressurs.navident()).startdato(LocalDate.now().minusYears(1)).sluttdato(null).build();
        var lederLederStateSegSelv = OrgEnhetLederState.builder().fid("LEDER_FID_1").orgEnhetId(ledersLederEnhet.id()).navident(ressurs.navident()).startdato(LocalDate.now().minusYears(1)).sluttdato(LocalDate.now().minusDays(15)).build();
        var lederslederState =   OrgEnhetLederState.builder().fid("LEDER_FID_2").orgEnhetId(ledersLedersLederEnhet.id()).navident(leder1.navident()).startdato(LocalDate.now().minusYears(1)).sluttdato(null).build();
        var lederlederState2 =       OrgEnhetLederState.builder().fid("LEDER_FID_3").orgEnhetId(ledersLederEnhet.id()).navident(leder2.navident()).startdato(LocalDate.now().minusDays(14)).sluttdato(null).build();
        orgEnhetLederStateRepository.update(lederStateSegSelv.fid(),lederStateSegSelv);
        orgEnhetLederStateRepository.update(lederLederStateSegSelv.fid(),lederLederStateSegSelv);
        orgEnhetLederStateRepository.update(lederslederState.fid(),lederslederState);
        orgEnhetLederStateRepository.update(lederlederState2.fid(),lederlederState2);

        final var response = gqlUtil.postForResource("ressurs/ledere_over_rekursivt.graphql");

        final var ledere = response.path("ressurs.ledere").entity(JsonNode.class).get();
        assertEquals(2, ledere.size());

        // Navident til leder på første nivå der ressurs ikke selv er leder skal returneres
        assertEquals(leder1.navident(),                  ledere.get(0).get("ressurs").get("navident").textValue());
        assertEquals(ot.gyldigFom(),                     LocalDate.parse(ledere.get(0).get("gyldigFom").textValue()));
        assertEquals(lederLederStateSegSelv.sluttdato(), LocalDate.parse(ledere.get(0).get("gyldigTom").textValue()));
        assertEquals(ledersLedersLederEnhet.id(),        ledere.get(0).get("orgEnhet").get("id").textValue());

        assertEquals(leder2.navident(),             ledere.get(1).get("ressurs").get("navident").textValue());
        assertEquals(lederlederState2.startdato(),  LocalDate.parse(ledere.get(1).get("gyldigFom").textValue()));
        assertEquals(ot.gyldigTom(),                LocalDate.parse(ledere.get(1).get("gyldigTom").textValue()));
        assertEquals(ledersLederEnhet.id(),         ledere.get(1).get("orgEnhet").get("id").textValue());
    }

    @Test
    @DisplayName("Hente kun leder med ansvar for daglig oppfølging når kunDagligOppfolging er true")
    void hente_kun_leder_med_daglig_oppfolging() {
        resetState();

        var ressurs = new RessursStateBuilder(1).navident("testNavIdent1").build();
        var dolLeder = new RessursStateBuilder(2).build();
        var fagLeder = new RessursStateBuilder(3).build();
        ressursStateRepository.update(ressurs);
        ressursStateRepository.update(dolLeder);
        ressursStateRepository.update(fagLeder);

        var dolEnhet = new OrgEnhetStateBuilder(1).id("ID_DOL").build();
        var fagEnhet = new OrgEnhetStateBuilder(2).id("ID_FAG").build();
        orgEnhetStateRepository.update(dolEnhet);
        orgEnhetStateRepository.update(fagEnhet);

        var dolOt = orgtilknytningState().toBuilder()
            .fid("FID_DOL")
            .navident(ressurs.navident())
            .orgEnhetId(dolEnhet.id())
            .erDagligOppfolging(true)
            .build();
        var fagOt = orgtilknytningState().toBuilder()
            .fid("FID_FAG")
            .navident(ressurs.navident())
            .orgEnhetId(fagEnhet.id())
            .erDagligOppfolging(false)
            .build();
        orgtilknytningStateRepository.update(dolOt.fid(), dolOt);
        orgtilknytningStateRepository.update(fagOt.fid(), fagOt);

        var dolLederState = OrgEnhetLederState.builder()
            .fid("LEDER_FID_DOL")
            .orgEnhetId(dolEnhet.id())
            .navident(dolLeder.navident())
            .startdato(LocalDate.now().minusYears(1))
            .build();
        var fagLederState = OrgEnhetLederState.builder()
            .fid("LEDER_FID_FAG")
            .orgEnhetId(fagEnhet.id())
            .navident(fagLeder.navident())
            .startdato(LocalDate.now().minusYears(1))
            .build();
        orgEnhetLederStateRepository.update(dolLederState.fid(), dolLederState);
        orgEnhetLederStateRepository.update(fagLederState.fid(), fagLederState);

        final var response = gqlUtil.postForResource("ressurs/ledere_kun_daglig_oppfolging.graphql");

        assertEquals(2, response.path("ressurs.alle").entity(JsonNode.class).get().size());

        final var dolLedere = response.path("ressurs.dol").entity(JsonNode.class).get();
        assertEquals(1, dolLedere.size());
        assertEquals(dolLeder.navident(), dolLedere.get(0).get("ressurs").get("navident").textValue());
        assertTrue(dolLedere.get(0).get("erDagligOppfolging").asBoolean());
    }
}
