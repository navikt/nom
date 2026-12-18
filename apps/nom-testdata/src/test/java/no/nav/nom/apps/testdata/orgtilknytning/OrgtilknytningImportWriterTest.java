package no.nav.nom.apps.testdata.orgtilknytning;

import no.nav.nom.apps.testdata.RepositoryDomainTestBase;
import no.nav.nom.apps.testdata.orgtilknytning.repository.OrgtilknytningStateRepository;
import no.nav.nom.contract.nom.Sektor;
import no.nav.nom.contract.nom.Tilknytningtype;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrgtilknytningImportWriterTest extends RepositoryDomainTestBase {
    private static final LocalDateTime TIMESTAMP = LocalDateTime.of(2026, 1, 2, 10, 0);

    @Autowired
    private OrgtilknytningImportWriter writer;
    @Autowired
    private OrgtilknytningStateRepository stateRepository;

    @Test
    void appendPreservesExistingAndContinuesSortIndex() {
        var testSett = createSet();
        stateRepository.create(testSett.id(), data(2, "existing"), audit());

        var result = writer.importer(testSett.id(), false, lest(2, data(0, "new")));

        assertThat(result).isEqualTo(new OrgtilknytningImportWriter.Resultat(2, 1, 1, 2));
        assertThat(stateRepository.findAll(testSett.id())).extracting(state -> state.data().fid())
            .containsExactly("existing", "new");
        assertThat(stateRepository.findAll(testSett.id())).extracting(state -> state.data().sortIdx())
            .containsExactly(2L, 3L);
    }

    @Test
    void appendsMoreThanOneChunkInFileOrder() {
        var testSett = createSet();
        var data = IntStream.range(0, 2_001).mapToObj(index -> data(index, "imported-" + index)).toList();

        var result = writer.importer(testSett.id(), false,
            new OrgtilknytningImportLeser.Resultat(data, 0, 2_001));

        assertThat(result).isEqualTo(new OrgtilknytningImportWriter.Resultat(2_001, 2_001, 0, 2_001));
        assertThat(stateRepository.findAll(testSett.id())).extracting(state -> state.data().sortIdx())
            .startsWith(0L, 1L).endsWith(1_999L, 2_000L);
    }

    @Test
    void replaceDeletesOnlyOrgtilknytningStateAndLinkedMessages() {
        var testSett = createSet();
        var oldState = orgtilknytningStateService.opprett(testSett.id(), data(0, "old"));
        var linked = orgtilknytningEvtsrcMsgService.opprett(testSett.id(), message(oldState.id(), 0));
        var standalone = orgtilknytningEvtsrcMsgService.opprett(testSett.id(), message(null, 1));

        var result = writer.importer(testSett.id(), true, lest(1, data(99, "replacement")));

        assertThat(result).isEqualTo(new OrgtilknytningImportWriter.Resultat(1, 1, 0, 1));
        assertThat(stateRepository.findAll(testSett.id())).extracting(state -> state.data().fid())
            .containsExactly("replacement");
        assertThat(stateRepository.findAll(testSett.id())).extracting(state -> state.data().sortIdx())
            .containsExactly(0L);
        assertThat(orgtilknytningEvtsrcMsgService.finnAlle(testSett.id())).containsExactly(standalone);
        assertThatThrownBy(() -> orgtilknytningEvtsrcMsgService.hent(testSett.id(), linked.id()))
            .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void refusesReplaceWhenEveryRowWasSkipped() {
        var testSett = createSet();
        var existing = orgtilknytningStateService.opprett(testSett.id(), data(0, "existing"));

        assertThatThrownBy(() -> writer.importer(testSett.id(), true,
            new OrgtilknytningImportLeser.Resultat(List.of(), 2, 2)))
            .isInstanceOf(ResponseStatusException.class);

        assertThat(stateRepository.findAll(testSett.id())).containsExactly(existing);
    }

    @Test
    void rejectsUnknownTestSet() {
        assertThatThrownBy(() -> writer.importer(Long.MAX_VALUE, false, lest(1, data(0, "new"))))
            .isInstanceOf(NoSuchElementException.class);
    }

    private static OrgtilknytningImportLeser.Resultat lest(long rows, OrgtilknytningState.Data... data) {
        var valid = List.of(data);
        return new OrgtilknytningImportLeser.Resultat(valid, rows - valid.size(), rows);
    }

    private static OrgtilknytningState.Data data(long sortIdx, String fid) {
        return new OrgtilknytningState.Data(sortIdx, TIMESTAMP, fid, "X990001", "org-1", Sektor.NAV_STATLIG,
            true, null, null, Tilknytningtype.FAST, "0001", List.of("0001"), null, null);
    }

    private static OrgtilknytningEvtsrcMsg.Data message(Long stateId, long sortIdx) {
        return new OrgtilknytningEvtsrcMsg.Data(stateId, sortIdx, TIMESTAMP, "object", "key", "message");
    }

    private static no.nav.nom.apps.testdata.common.repository.Audit.Endring audit() {
        return new no.nav.nom.apps.testdata.common.repository.Audit.Endring(TIMESTAMP, "import-test");
    }
}
