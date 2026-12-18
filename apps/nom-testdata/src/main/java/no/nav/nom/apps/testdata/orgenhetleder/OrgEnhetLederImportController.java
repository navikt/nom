package no.nav.nom.apps.testdata.orgenhetleder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.NoSuchElementException;

import static no.nav.nom.apps.testdata.common.SwaggerConfig.BEARER_TOKEN;

@RestController
@RequestMapping("/api/admin/orgenhetledere/import")
public class OrgEnhetLederImportController {
    private static final Logger log = LoggerFactory.getLogger(OrgEnhetLederImportController.class);

    private final OrgEnhetLederImportLeser leser;
    private final OrgEnhetLederImportWriter writer;

    public OrgEnhetLederImportController(OrgEnhetLederImportLeser leser, OrgEnhetLederImportWriter writer) {
        this.leser = leser;
        this.writer = writer;
    }

    @Operation(
        description = """
            Importerer leder-state fra data.orgEnheter[].orgEnhet.ledere i en JSON-fil i GCP-bucket.
            Bare navident, orgenhet-ID og lederperioden importeres. Øvrige ressursfelt ignoreres.
            Når erstattEksisterende er true slettes bare eksisterende leder-state og relaterte ledemeldinger
            i valgt testsett.
            """,
        security = @SecurityRequirement(name = BEARER_TOKEN)
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lederne ble importert"),
        @ApiResponse(responseCode = "400", description = "Ugyldig forespørsel eller importfil"),
        @ApiResponse(responseCode = "401", description = "Ikke autentisert"),
        @ApiResponse(responseCode = "403", description = "Mangler NOM_ADMIN"),
        @ApiResponse(responseCode = "404", description = "Importfilen eller testsettet finnes ikke")
    })
    @PostMapping
    public OrgEnhetLederImportWriter.Resultat importer(@RequestBody ImportRequest request) {
        Instant start = Instant.now();
        if (request == null || request.filnavn() == null || request.filnavn().isBlank()
            || request.testSettId() == null || request.testSettId() <= 0
            || request.erstattEksisterende() == null) {
            throw new UgyldigImportRequestException();
        }

        try {
            OrgEnhetLederImportLeser.Resultat lest = leser.les(request.filnavn());
            OrgEnhetLederImportWriter.Resultat resultat = writer.importer(
                request.testSettId(), request.erstattEksisterende(), lest
            );
            log.info("Lederimport fullført: antallLedereIFil={} antallOpprettet={} antallHoppetOver={} "
                    + "antallTotalt={} erstattEksisterende={} varighetMs={} utfall=ok",
                resultat.antallLedereIFil(), resultat.antallOpprettet(), resultat.antallHoppetOver(),
                resultat.antallTotalt(), request.erstattEksisterende(),
                Duration.between(start, Instant.now()).toMillis());
            return resultat;
        } catch (ResponseStatusException exception) {
            log.info("Lederimport avbrutt: utfall=feil varighetMs={}",
                Duration.between(start, Instant.now()).toMillis());
            throw exception;
        } catch (NoSuchElementException exception) {
            log.info("Lederimport avbrutt: utfall=manglende-testsett varighetMs={}",
                Duration.between(start, Instant.now()).toMillis());
            throw exception;
        }
    }

    @ExceptionHandler(UgyldigImportRequestException.class)
    ResponseEntity<ProblemDetail> ugyldigRequest() {
        return problem(HttpStatus.BAD_REQUEST, "Ugyldig importforespørsel");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> ugyldigJson() {
        return problem(HttpStatus.BAD_REQUEST, "Forespørselen inneholder ugyldig JSON eller mangler obligatoriske felt");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> lesefeil(ResponseStatusException exception) {
        HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
        String detail = switch (status) {
            case BAD_REQUEST -> "Importfilen er ugyldig";
            case NOT_FOUND -> "Importfilen finnes ikke";
            case SERVICE_UNAVAILABLE -> "Importtjenesten er midlertidig utilgjengelig";
            default -> "Importen kunne ikke fullføres";
        };
        return problem(status, detail);
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ProblemDetail> testSettIkkeFunnet() {
        return problem(HttpStatus.NOT_FOUND, "Testsettet finnes ikke");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> uventetFeil(Exception exception) {
        log.error("Lederimport feilet: utfall=uventet-feil exceptionType={}",
            exception.getClass().getName());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Importen kunne ikke fullføres");
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        return ResponseEntity.status(status).body(problem);
    }

    public record ImportRequest(String filnavn, Long testSettId, Boolean erstattEksisterende) {}

    private static final class UgyldigImportRequestException extends RuntimeException {}
}
