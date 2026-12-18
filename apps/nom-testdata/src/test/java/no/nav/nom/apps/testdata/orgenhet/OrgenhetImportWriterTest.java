package no.nav.nom.apps.testdata.orgenhet;

import no.nav.nom.apps.testdata.RepositoryDomainTestBase;
import no.nav.nom.apps.testdata.orgenhetleder.OrgEnhetLederState;
import no.nav.nom.apps.testdata.orgtilknytning.OrgtilknytningState;
import no.nav.nom.contract.nom.NomNivaa;
import no.nav.nom.contract.nom.OrgEnhetsType;
import no.nav.nom.contract.nom.Sektor;
import no.nav.nom.contract.nom.Tilknytningtype;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrgenhetImportWriterTest extends RepositoryDomainTestBase {
    private static final LocalDateTime TIMESTAMP = LocalDateTime.of(2026, 1, 2, 10, 0);

    @Autowired
    private OrgenhetImportWriter importWriter;

    @Test
    void appendsInFileOrderStartingAfterMaximumSortIndexAndAllowsDuplicateIds() {
        var testSett = createSet();
        orgenhetStateRepository.create(testSett.id(), data(1, "same-id"), audit());
        orgenhetStateRepository.create(testSett.id(), data(4, "existing"), audit());

        var resultat = importWriter.importer(testSett.id(), false, List.of(
            data(99, "same-id"), data(0, "same-id")
        ));

        assertThat(resultat).isEqualTo(new OrgenhetImportWriter.Resultat(2, 2, 4));
        assertThat(orgenhetStateRepository.findAll(testSett.id()))
            .extracting(state -> state.data().sortIdx())
            .containsExactly(1L, 4L, 5L, 6L);
        assertThat(orgenhetStateRepository.findByTestSetIdAndOrgUnitId(testSett.id(), "same-id"))
            .hasSize(3);
    }

    @Test
    void appendsMoreThanOneChunkInFileOrderAndReturnsCounts() {
        var testSett = createSet();
        var existing = orgenhetStateRepository.create(testSett.id(), data(4, "existing"), audit());
        List<OrgenhetState.Data> enheter = IntStream.range(0, 3_001)
            .mapToObj(index -> data(index, "imported-" + index))
            .toList();

        var resultat = importWriter.importer(testSett.id(), false, enheter);

        assertThat(resultat).isEqualTo(new OrgenhetImportWriter.Resultat(3_001, 3_001, 3_002));
        var opprettede = orgenhetStateRepository.findAll(testSett.id());
        assertThat(opprettede).hasSize(3_002);
        assertThat(opprettede.getFirst()).isEqualTo(existing);
        assertThat(opprettede).extracting(state -> state.data().orgenhetId())
            .containsExactlyElementsOf(Stream.concat(
                Stream.of("existing"), IntStream.range(0, 3_001).mapToObj(index -> "imported-" + index)
            ).toList());
        assertThat(opprettede.get(1).data().sortIdx()).isEqualTo(5);
        assertThat(opprettede.getLast().data().sortIdx()).isEqualTo(3_005);
    }

    @Test
    void replaceDeletesLinkedMessagesButKeepsStandaloneAndOtherStateDomains() {
        var testSett = createSet();
        var otherTestSett = createSet();
        var oldState = orgenhetStateService.opprett(testSett.id(), data(0, "old"));
        var linkedMessage = orgenhetEvtsrcMsgService.opprett(testSett.id(), message(oldState.id(), 0));
        var standaloneMessage = orgenhetEvtsrcMsgService.opprett(testSett.id(), message(null, 1));
        var otherState = orgenhetStateService.opprett(otherTestSett.id(), data(0, "other-set"));
        var otherMessage = orgenhetEvtsrcMsgService.opprett(otherTestSett.id(), message(null, 0));
        OrgEnhetLederState leader = orgEnhetLederStateService.opprett(testSett.id(), leaderData("old"));
        OrgtilknytningState orgtilknytning = orgtilknytningStateService.opprett(testSett.id(), orgtilknytningData("old"));

        var resultat = importWriter.importer(testSett.id(), true, List.of(data(17, "replacement")));

        assertThat(resultat).isEqualTo(new OrgenhetImportWriter.Resultat(1, 1, 1));
        assertThat(orgenhetStateRepository.findAll(testSett.id())).extracting(state -> state.data().orgenhetId())
            .containsExactly("replacement");
        assertThat(orgenhetEvtsrcMsgService.finnAlle(testSett.id())).containsExactly(standaloneMessage);
        assertThatThrownBy(() -> orgenhetEvtsrcMsgService.hent(testSett.id(), linkedMessage.id()))
            .isInstanceOf(NoSuchElementException.class);
        assertThat(orgenhetStateRepository.findAll(otherTestSett.id())).containsExactly(otherState);
        assertThat(orgenhetEvtsrcMsgService.finnAlle(otherTestSett.id())).containsExactly(otherMessage);
        assertThat(orgEnhetLederStateService.finnAlle(testSett.id())).containsExactly(leader);
        assertThat(orgEnhetLederStateService.finnAlle(testSett.id()).getFirst().data().orgEnhetId()).isEqualTo("old");
        assertThat(orgtilknytningStateService.finnAlle(testSett.id())).containsExactly(orgtilknytning);
        assertThat(orgtilknytningStateService.finnAlle(testSett.id()).getFirst().data().orgEnhetId()).isEqualTo("old");
    }

    @Test
    void rejectsUnknownTestSet() {
        assertThatThrownBy(() -> importWriter.importer(Long.MAX_VALUE, false, List.of(data(0, "new"))))
            .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void replaceRollsBackWhenSecondChunkInsertFailsAfterDeletion() {
        var testSett = createSet();
        var oldState = orgenhetStateService.opprett(testSett.id(), data(0, "original"));
        var linkedMessage = orgenhetEvtsrcMsgService.opprett(testSett.id(), message(oldState.id(), 0));
        var standaloneMessage = orgenhetEvtsrcMsgService.opprett(testSett.id(), message(null, 1));
        var invalidData = new OrgenhetState.Data(
            0, null, "fid", "invalid", "Invalid", null, null, null, null,
            null, null, null, null, null, null
        );
        var enheter = new ArrayList<>(IntStream.range(0, 3_000)
            .mapToObj(index -> data(index, "valid-" + index))
            .toList());
        enheter.add(invalidData);

        assertThatThrownBy(() -> importWriter.importer(testSett.id(), true, enheter))
            .isInstanceOf(RuntimeException.class);

        assertThat(orgenhetStateRepository.findAll(testSett.id())).containsExactly(oldState);
        assertThat(orgenhetEvtsrcMsgService.finnAlle(testSett.id())).containsExactly(linkedMessage, standaloneMessage);
    }

    private static OrgenhetState.Data data(long sortIdx, String orgenhetId) {
        return new OrgenhetState.Data(
            sortIdx, TIMESTAMP, "fid-" + orgenhetId, orgenhetId, "Synthetic unit",
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), OrgEnhetsType.values()[0], NomNivaa.values()[0],
            "unique-agresso", "agresso", "agresso-level", "agresso-type", "access", "cost"
        );
    }

    private static OrgenhetEvtsrcMsg.Data message(Long stateId, long sortIdx) {
        return new OrgenhetEvtsrcMsg.Data(stateId, sortIdx, TIMESTAMP, "object", "key", "message");
    }

    private static OrgEnhetLederState.Data leaderData(String orgenhetId) {
        return new OrgEnhetLederState.Data(
            0, TIMESTAMP, "leader-fid", "leader-navident", orgenhetId, LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31), "leader-editor"
        );
    }

    private static OrgtilknytningState.Data orgtilknytningData(String orgenhetId) {
        return new OrgtilknytningState.Data(
            0, TIMESTAMP, "orgtilknytning-fid", "navident", orgenhetId, Sektor.values()[0], true,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), Tilknytningtype.values()[0],
            "workplace", List.of("workplace-a"), null, "editor"
        );
    }

    private static no.nav.nom.apps.testdata.common.repository.Audit.Endring audit() {
        return new no.nav.nom.apps.testdata.common.repository.Audit.Endring(TIMESTAMP, "import-test");
    }
}
