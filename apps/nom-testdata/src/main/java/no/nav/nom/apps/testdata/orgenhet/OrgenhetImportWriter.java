package no.nav.nom.apps.testdata.orgenhet;

import no.nav.nom.apps.testdata.common.AuditService;
import no.nav.nom.apps.testdata.orgenhet.repository.OrgenhetStateRepository;
import no.nav.nom.apps.testdata.testsett.locking.TestSettPessimisticLocking;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OrgenhetImportWriter {
    private final OrgenhetStateRepository stateRepository;
    private final OrgenhetStateService stateService;
    private final TestSettPessimisticLocking testSettPessimisticLocking;
    private final AuditService auditService;

    public OrgenhetImportWriter(
        OrgenhetStateRepository stateRepository,
        OrgenhetStateService stateService,
        TestSettPessimisticLocking testSettPessimisticLocking,
        AuditService auditService
    ) {
        this.stateRepository = stateRepository;
        this.stateService = stateService;
        this.testSettPessimisticLocking = testSettPessimisticLocking;
        this.auditService = auditService;
    }

    @Transactional
    public Resultat importer(long testSettId, boolean erstattEksisterende, List<OrgenhetState.Data> enheter) {
        testSettPessimisticLocking.lockTestSett(testSettId);
        if (erstattEksisterende) {
            stateService.slettAlle(testSettId, true);
        }

        long firstSortIdx = erstattEksisterende ? 0 : stateRepository.nextSortIndex(testSettId);
        var endring = auditService.endring();
        stateRepository.createAll(testSettId, enheter, firstSortIdx, endring);

        return new Resultat(enheter.size(), enheter.size(), stateRepository.countByTestSetId(testSettId));
    }

    public record Resultat(long antallEnheterIFil, long antallOpprettet, long antallTotalt) {}
}
