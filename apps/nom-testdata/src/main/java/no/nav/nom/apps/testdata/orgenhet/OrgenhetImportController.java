package no.nav.nom.apps.testdata.orgenhet;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;

import static no.nav.nom.apps.testdata.common.SwaggerConfig.BEARER_TOKEN;

@RestController
@RequestMapping("/api/admin/orgenheter/import")
public class OrgenhetImportController {

    private static final Logger log = LoggerFactory.getLogger(OrgenhetImportController.class);

    private final OrgenhetImportLeser leser;
    private final OrgenhetImportWriter writer;

    public OrgenhetImportController(OrgenhetImportLeser leser, OrgenhetImportWriter writer) {
        this.leser = leser;
        this.writer = writer;
    }


    @Operation(
        description = """
        Importer orgenheter fra en JSON-fil i GCP-bucket.
        Bruk følgende GQL:
              query aktiveEnheterINavOrganisasjonen {
                orgEnheter(filter:  {
                    organiseringSelection: UNDER_TOPPNODE_NAV
                    periodiskUtvalg: AKTIVE
                  }) {
                  orgEnhet {
                    id
                    navn
                    nomNivaa
                    orgEnhetsType
                    tilgangsenhetId
                    kostnadsstedId
                    gyldigFom
                    gyldigTom
                    agressoInfo {
                      agressoId
                      agressoOrgNiv
                      agressoOrgenhetType
                    }
                    ledere (utvalg: AKTIVE) {
                      gyldigFom
                      gyldigTom
                      ressurs {
                        navident
                      }
                    }
                    overEnhet: organiseringer(retning: over) {
                      gyldigFom
                      gyldigTom
                      orgEnhet {
                        id
                        navn
                      }
                    }
                  }
                }
              }
        """,
        security = @SecurityRequirement(name = BEARER_TOKEN)
    )
    @ApiResponses(
        {
            @ApiResponse(responseCode = "200", description = "Success"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
        }
    )
    @PostMapping
    public OrgenhetImportWriter.Resultat importer(@RequestBody ImportRequest request) {
        Instant start = Instant.now();
        if (request == null || request.filnavn() == null || request.filnavn().isBlank()) {
            throw new UgyldigImportRequestException();
        }
        if (request.testSettId() == null || request.testSettId() <= 0 || request.erstattEksisterende() == null) {
            throw new UgyldigImportRequestException();
        }

        try {
            List<OrgenhetState.Data> enheter = leser.les(request.filnavn());
            OrgenhetImportWriter.Resultat resultat = writer.importer(
                    request.testSettId(), request.erstattEksisterende(), enheter);
            log.info("Orgenhetimport fullført: antallEnheterIFil={} antallOpprettet={} antallTotalt={} erstattEksisterende={} varighetMs={} utfall=ok",
                    resultat.antallEnheterIFil(), resultat.antallOpprettet(), resultat.antallTotalt(),
                    request.erstattEksisterende(), Duration.between(start, Instant.now()).toMillis());
            return resultat;
        } catch (ResponseStatusException exception) {
            log.info("Ressursimport avbrutt: utfall=feil varighetMs={}, msg={}",
                Duration.between(start, Instant.now()).toMillis(), exception.getReason());
            throw exception;
        } catch (NoSuchElementException exception) {
            log.info("Orgenhetimport avbrutt: utfall=manglende-testsett varighetMs={}",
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
    ResponseEntity<ProblemDetail> uventetFeil() {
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
