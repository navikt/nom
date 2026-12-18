package no.nav.nom.apps.testdata.organisering;

import no.nav.nom.apps.testdata.common.AuditService;
import no.nav.nom.apps.testdata.organisering.repository.OrganiseringStateRepository;
import no.nav.nom.apps.testdata.testsett.locking.TestSettPessimisticLocking;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrganiseringImportWriter {
    private final OrganiseringStateRepository stateRepository;
    private final OrganiseringStateService stateService;
    private final TestSettPessimisticLocking testSettPessimisticLocking;
    private final AuditService auditService;

    public OrganiseringImportWriter(
        OrganiseringStateRepository stateRepository,
        OrganiseringStateService stateService,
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
        long testSettId, boolean erstattEksisterende, OrganiseringImportLeser.Resultat lest
    ) {
        if (erstattEksisterende && lest.organiseringer().isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Erstatning krever minst én gyldig organisering"
            );
        }

        testSettPessimisticLocking.lockTestSett(testSettId);
        if (erstattEksisterende) {
            stateService.slettAlle(testSettId, true);
        }

        long firstSortIdx = erstattEksisterende ? 0 : stateRepository.nextSortIndex(testSettId);
        stateRepository.createAll(testSettId, lest.organiseringer(), firstSortIdx, auditService.endring());
        return new Resultat(
            lest.antallRaderIFil(),
            lest.organiseringer().size(),
            lest.antallHoppetOver(),
            stateRepository.countByTestSetId(testSettId)
        );
    }

    public record Resultat(
        long antallOrganiseringerIFil,
        long antallOpprettet,
        long antallHoppetOver,
        long antallTotalt
    ) {}
}
