package no.nav.nom.apps.testdata.organisering;

import no.nav.nom.apps.testdata.RepositoryDomainTestBase;
import no.nav.nom.apps.testdata.organisering.repository.OrganiseringStateRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrganiseringImportWriterTest extends RepositoryDomainTestBase {
    private static final LocalDateTime TIMESTAMP = LocalDateTime.of(2026, 1, 2, 10, 0);

    @Autowired
    private OrganiseringImportWriter writer;
    @Autowired
    private OrganiseringStateRepository stateRepository;

    @Test
    void appendPreservesExistingAndContinuesSortIndex() {
        var testSett = createSet();
        stateRepository.create(testSett.id(), data(2, "existing"), audit());

        var result = writer.importer(testSett.id(), false, lest(2, data(0, "new")));

        assertThat(result).isEqualTo(new OrganiseringImportWriter.Resultat(2, 1, 1, 2));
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
            new OrganiseringImportLeser.Resultat(data, 0, 2_001));

        assertThat(result).isEqualTo(new OrganiseringImportWriter.Resultat(2_001, 2_001, 0, 2_001));
        assertThat(stateRepository.findAll(testSett.id())).extracting(state -> state.data().sortIdx())
            .startsWith(0L, 1L).endsWith(1_999L, 2_000L);
    }

    @Test
    void replaceDeletesOnlyOrganiseringStateAndLinkedMessages() {
        var testSett = createSet();
        var oldState = organiseringStateService.opprett(testSett.id(), data(0, "old"));
        var linked = organiseringEvtsrcMsgService.opprett(testSett.id(), message(oldState.id(), 0));
        var standalone = organiseringEvtsrcMsgService.opprett(testSett.id(), message(null, 1));

        var result = writer.importer(testSett.id(), true, lest(1, data(99, "replacement")));

        assertThat(result).isEqualTo(new OrganiseringImportWriter.Resultat(1, 1, 0, 1));
        assertThat(stateRepository.findAll(testSett.id())).extracting(state -> state.data().fid())
            .containsExactly("replacement");
        assertThat(organiseringEvtsrcMsgService.finnAlle(testSett.id())).containsExactly(standalone);
        assertThatThrownBy(() -> organiseringEvtsrcMsgService.hent(testSett.id(), linked.id()))
            .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void refusesReplaceWhenEveryRowWasSkipped() {
        var testSett = createSet();
        var existing = organiseringStateService.opprett(testSett.id(), data(0, "existing"));

        assertThatThrownBy(() -> writer.importer(testSett.id(), true,
            new OrganiseringImportLeser.Resultat(List.of(), 2, 2)))
            .isInstanceOf(ResponseStatusException.class);

        assertThat(stateRepository.findAll(testSett.id())).containsExactly(existing);
    }

    private static OrganiseringImportLeser.Resultat lest(long rows, OrganiseringState.Data... data) {
        var valid = List.of(data);
        return new OrganiseringImportLeser.Resultat(valid, rows - valid.size(), rows);
    }

    private static OrganiseringState.Data data(long sortIdx, String fid) {
        return new OrganiseringState.Data(sortIdx, TIMESTAMP, fid, "unit-1", "Unit", "parent-1",
            "Parent", LocalDate.of(2025, 1, 1), null);
    }

    private static OrganiseringEvtsrcMsg.Data message(Long stateId, long sortIdx) {
        return new OrganiseringEvtsrcMsg.Data(stateId, sortIdx, TIMESTAMP, "object", "key", "message");
    }

    private static no.nav.nom.apps.testdata.common.repository.Audit.Endring audit() {
        return new no.nav.nom.apps.testdata.common.repository.Audit.Endring(TIMESTAMP, "import-test");
    }
}
