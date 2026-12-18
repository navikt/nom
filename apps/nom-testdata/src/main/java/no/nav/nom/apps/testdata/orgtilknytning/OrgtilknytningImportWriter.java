package no.nav.nom.apps.testdata.orgtilknytning;

import no.nav.nom.apps.testdata.common.AuditService;
import no.nav.nom.apps.testdata.orgtilknytning.repository.OrgtilknytningStateRepository;
import no.nav.nom.apps.testdata.testsett.locking.TestSettPessimisticLocking;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrgtilknytningImportWriter {
    private final OrgtilknytningStateRepository stateRepository;
    private final OrgtilknytningStateService stateService;
    private final TestSettPessimisticLocking testSettPessimisticLocking;
    private final AuditService auditService;

    public OrgtilknytningImportWriter(
        OrgtilknytningStateRepository stateRepository,
        OrgtilknytningStateService stateService,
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
        long testSettId, boolean erstattEksisterende, OrgtilknytningImportLeser.Resultat lest
    ) {
        if (erstattEksisterende && lest.orgtilknytninger().isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Erstatning krever minst én gyldig orgtilknytning"
            );
        }

        testSettPessimisticLocking.lockTestSett(testSettId);
        if (erstattEksisterende) {
            stateService.slettAlle(testSettId, true);
        }

        long firstSortIdx = erstattEksisterende ? 0 : stateRepository.nextSortIndex(testSettId);
        stateRepository.createAll(testSettId, lest.orgtilknytninger(), firstSortIdx, auditService.endring());
        return new Resultat(
            lest.antallRaderIFil(),
            lest.orgtilknytninger().size(),
            lest.antallHoppetOver(),
            stateRepository.countByTestSetId(testSettId)
        );
    }

    public record Resultat(
        long antallOrgtilknytningerIFil,
        long antallOpprettet,
        long antallHoppetOver,
        long antallTotalt
    ) {}
}
