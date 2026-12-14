package no.nav.nom.apps.testdata.ressurs;

import no.nav.nom.apps.testdata.common.AuditService;
import no.nav.nom.apps.testdata.ressurs.repository.RessursStateRepository;
import no.nav.nom.apps.testdata.testsett.locking.TestSettPessimisticLocking;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RessursImportWriter {
    private final RessursStateRepository stateRepository;
    private final RessursStateService stateService;
    private final TestSettPessimisticLocking testSettPessimisticLocking;
    private final AuditService auditService;

    public RessursImportWriter(
        RessursStateRepository stateRepository,
        RessursStateService stateService,
        TestSettPessimisticLocking testSettPessimisticLocking,
        AuditService auditService
    ) {
        this.stateRepository = stateRepository;
        this.stateService = stateService;
        this.testSettPessimisticLocking = testSettPessimisticLocking;
        this.auditService = auditService;
    }

    @Transactional
    public Resultat importer(long testSettId, boolean erstattEksisterende, RessursImportLeser.Resultat lest) {
        if (erstattEksisterende && lest.ressurser().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Erstatning krever minst én gyldig ressurs");
        }

        testSettPessimisticLocking.lockTestSett(testSettId);
        if (erstattEksisterende) {
            stateService.slettAlle(testSettId, true);
        }

        long firstSortIdx = erstattEksisterende ? 0 : stateRepository.nextSortIndex(testSettId);
        stateRepository.createAll(testSettId, lest.ressurser(), firstSortIdx, auditService.endring());
        return new Resultat(
            lest.antallRaderIFil(),
            lest.ressurser().size(),
            lest.antallHoppetOver(),
            stateRepository.countByTestSetId(testSettId)
        );
    }

    public record Resultat(
        long antallRessurserIFil,
        long antallOpprettet,
        long antallHoppetOver,
        long antallTotalt
    ) {}
}
