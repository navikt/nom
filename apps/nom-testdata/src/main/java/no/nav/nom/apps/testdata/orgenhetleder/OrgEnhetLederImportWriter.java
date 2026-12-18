package no.nav.nom.apps.testdata.orgenhetleder;

import no.nav.nom.apps.testdata.common.AuditService;
import no.nav.nom.apps.testdata.orgenhetleder.repository.OrgEnhetLederStateRepository;
import no.nav.nom.apps.testdata.testsett.locking.TestSettPessimisticLocking;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrgEnhetLederImportWriter {
    private final OrgEnhetLederStateRepository stateRepository;
    private final OrgEnhetLederStateService stateService;
    private final TestSettPessimisticLocking testSettPessimisticLocking;
    private final AuditService auditService;

    public OrgEnhetLederImportWriter(
        OrgEnhetLederStateRepository stateRepository,
        OrgEnhetLederStateService stateService,
        TestSettPessimisticLocking testSettPessimisticLocking,
        AuditService auditService
    ) {
        this.stateRepository = stateRepository;
        this.stateService = stateService;
        this.testSettPessimisticLocking = testSettPessimisticLocking;
        this.auditService = auditService;
    }

    @Transactional
    public Resultat importer(
        long testSettId, boolean erstattEksisterende, OrgEnhetLederImportLeser.Resultat lest
    ) {
        if (erstattEksisterende && lest.ledere().isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Erstatning krever minst én gyldig leder"
            );
        }

        testSettPessimisticLocking.lockTestSett(testSettId);
        if (erstattEksisterende) {
            stateService.slettAlle(testSettId, true);
        }

        long firstSortIdx = erstattEksisterende ? 0 : stateRepository.nextSortIndex(testSettId);
        stateRepository.createAll(testSettId, lest.ledere(), firstSortIdx, auditService.endring());
        return new Resultat(
            lest.antallRaderIFil(),
            lest.ledere().size(),
            lest.antallHoppetOver(),
            stateRepository.countByTestSetId(testSettId)
        );
    }

    public record Resultat(
        long antallLedereIFil,
        long antallOpprettet,
        long antallHoppetOver,
        long antallTotalt
    ) {}
}
