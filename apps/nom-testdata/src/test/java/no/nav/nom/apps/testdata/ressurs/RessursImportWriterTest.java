package no.nav.nom.apps.testdata.ressurs;

import no.nav.nom.apps.testdata.RepositoryDomainTestBase;
import no.nav.nom.apps.testdata.ressurs.repository.RessursStateRepository;
import no.nav.nom.contract.nom.Sektor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RessursImportWriterTest extends RepositoryDomainTestBase {
    private static final LocalDateTime TIMESTAMP = LocalDateTime.of(2026, 1, 2, 10, 0);

    @Autowired
    private RessursImportWriter writer;
    @Autowired
    private RessursStateRepository ressursStateRepository;

    @Test
    void appendsAfterMaximumSortIndexAndReturnsCounts() {
        var testSett = createSet();
        ressursStateRepository.create(testSett.id(), data(1, "existing"), audit());

        var result = writer.importer(testSett.id(), false, lest(3, data(0, "new")));

        assertThat(result).isEqualTo(new RessursImportWriter.Resultat(3, 1, 2, 2));
        assertThat(ressursStateRepository.findAll(testSett.id()))
            .extracting(state -> state.data().fid()).containsExactly("existing", "new");
        assertThat(ressursStateRepository.findAll(testSett.id()))
            .extracting(state -> state.data().sortIdx()).containsExactly(1L, 2L);
    }

    @Test
    void appendsMoreThanOneChunkInFileOrder() {
        var testSett = createSet();
        var ressurser = IntStream.range(0, 2_001)
            .mapToObj(index -> data(index, "imported-" + index))
            .toList();

        var result = writer.importer(testSett.id(), false, new RessursImportLeser.Resultat(ressurser, 0, 2_001));

        assertThat(result).isEqualTo(new RessursImportWriter.Resultat(2_001, 2_001, 0, 2_001));
        assertThat(ressursStateRepository.findAll(testSett.id()))
            .extracting(state -> state.data().sortIdx())
            .startsWith(0L, 1L)
            .endsWith(1_999L, 2_000L);
    }

    @Test
    void replaceDeletesExistingStateAndLinkedMessagesButKeepsStandaloneMessages() {
        var testSett = createSet();
        var oldState = ressursStateService.opprett(testSett.id(), data(0, "old"));
        var linkedMessage = ressursEvtsrcMsgService.opprett(testSett.id(), message(oldState.id(), 0));
        var standaloneMessage = ressursEvtsrcMsgService.opprett(testSett.id(), message(null, 1));

        var result = writer.importer(testSett.id(), true, lest(2, data(99, "replacement")));

        assertThat(result).isEqualTo(new RessursImportWriter.Resultat(2, 1, 1, 1));
        assertThat(ressursStateRepository.findAll(testSett.id())).extracting(state -> state.data().fid())
            .containsExactly("replacement");
        assertThat(ressursStateRepository.findAll(testSett.id())).extracting(state -> state.data().sortIdx())
            .containsExactly(0L);
        assertThat(ressursEvtsrcMsgService.finnAlle(testSett.id())).containsExactly(standaloneMessage);
        assertThatThrownBy(() -> ressursEvtsrcMsgService.hent(testSett.id(), linkedMessage.id()))
            .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void refusesReplaceWhenEveryRowWasSkipped() {
        var testSett = createSet();
        var existing = ressursStateService.opprett(testSett.id(), data(0, "existing"));

        assertThatThrownBy(() -> writer.importer(testSett.id(), true, new RessursImportLeser.Resultat(List.of(), 2, 2)))
            .isInstanceOf(ResponseStatusException.class);

        assertThat(ressursStateRepository.findAll(testSett.id())).containsExactly(existing);
    }

    @Test
    void replaceRollsBackWhenInsertFailsAfterDeletion() {
        var testSett = createSet();
        var oldState = ressursStateService.opprett(testSett.id(), data(0, "old"));
        var linkedMessage = ressursEvtsrcMsgService.opprett(testSett.id(), message(oldState.id(), 0));
        var valid = new ArrayList<>(IntStream.range(0, 3_000)
            .mapToObj(index -> data(index, "valid-" + index)).toList());
        valid.add(new RessursState.Data(0, null, "invalid", "010190*****", "T-invalid", Sektor.NAV_STATLIG,
            "Synthetic", null, "User", null, null, null, null, null, null, List.of(), null, null, null));

        assertThatThrownBy(() -> writer.importer(testSett.id(), true, new RessursImportLeser.Resultat(valid, 0, valid.size())))
            .isInstanceOf(RuntimeException.class);

        assertThat(ressursStateRepository.findAll(testSett.id())).containsExactly(oldState);
        assertThat(ressursEvtsrcMsgService.finnAlle(testSett.id())).containsExactly(linkedMessage);
    }

    @Test
    void rejectsUnknownTestSet() {
        assertThatThrownBy(() -> writer.importer(Long.MAX_VALUE, false, lest(1, data(0, "new"))))
            .isInstanceOf(NoSuchElementException.class);
    }

    private static RessursImportLeser.Resultat lest(long rows, RessursState.Data... data) {
        var valid = List.of(data);
        return new RessursImportLeser.Resultat(valid, rows - valid.size(), rows);
    }

    private static RessursState.Data data(long sortIdx, String fid) {
        return new RessursState.Data(sortIdx, TIMESTAMP, fid, "010190*****", "X990001", Sektor.NAV_STATLIG,
            "Synthetic", null, "User", "90000000", null, "90000000", null, null,
            "0001", List.of("0001"), null, null, null);
    }

    private static RessursEvtsrcMsg.Data message(Long stateId, long sortIdx) {
        return new RessursEvtsrcMsg.Data(stateId, sortIdx, TIMESTAMP, "object", "key", "message");
    }

    private static no.nav.nom.apps.testdata.common.repository.Audit.Endring audit() {
        return new no.nav.nom.apps.testdata.common.repository.Audit.Endring(TIMESTAMP, "import-test");
    }
}
