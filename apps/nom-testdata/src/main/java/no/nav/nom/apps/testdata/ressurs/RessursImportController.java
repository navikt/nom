package no.nav.nom.apps.testdata.ressurs;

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
@RequestMapping("/api/admin/ressurser/import")
public class RessursImportController {
    private static final Logger log = LoggerFactory.getLogger(RessursImportController.class);

    private final RessursImportLeser leser;
    private final RessursImportWriter writer;

    public RessursImportController(RessursImportLeser leser, RessursImportWriter writer) {
        this.leser = leser;
        this.writer = writer;
    }

    @Operation(
        description = """
            Importerer ressurs-state fra en JSON-fil i GCP-bucket. Filen forventer data.ressurser med code,
            id og ressurs. Rader med annen code enn OK eller manglende obligatoriske felt hoppes over.
            E-post og orgTilknytninger importeres ikke.
            Når erstattEksisterende er true slettes eksisterende ressurs-state og relaterte ressursmeldinger.
            Bruk følgende GQL:
                      query ressurser {
                          ressurser(
                            filter:  {
                               identTypeSelection: STANDARD
                               periodiskUtvalg: AKTIVE
                            }
                          ) {
                              code
                              id
                              ressurs {
                                personident
                                navident
                                fornavn
                                etternavn
                                gjeldendeSektor
                                identType
                                startdato
                                sluttdato
                                epost
                                primaryTelefon
                                telefon {
                                  nummer
                                  type
                                }
                                primaryFysiskBrukersted
                                additionalFysiskeBrukerstederNummer
                                gjeldendeTilknytningtype
                                orgTilknytninger(utvalg: AKTIVE) {
                                  orgEnhet {
                                    id
                                    navn
                                  }
                                  gyldigFom
                                  gyldigTom
                                  erDagligOppfolging
                                  sektor
                                  tilknytningType
                                  primaryFysiskBrukersted
                                  additionalFysiskeBrukerstederNummer
                                }
                              }
                          }
                      }
            """,
        security = @SecurityRequirement(name = BEARER_TOKEN)
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Ressursene ble importert"),
        @ApiResponse(responseCode = "400", description = "Ugyldig forespørsel eller importfil"),
        @ApiResponse(responseCode = "401", description = "Ikke autentisert"),
        @ApiResponse(responseCode = "403", description = "Mangler NOM_ADMIN"),
        @ApiResponse(responseCode = "404", description = "Importfilen eller testsettet finnes ikke")
    })
    @PostMapping
    public RessursImportWriter.Resultat importer(@RequestBody ImportRequest request) {
        Instant start = Instant.now();
        if (request == null || request.filnavn() == null || request.filnavn().isBlank()
            || request.testSettId() == null || request.testSettId() <= 0
            || request.erstattEksisterende() == null) {
            throw new UgyldigImportRequestException();
        }

        try {
            RessursImportLeser.Resultat lest = leser.les(request.filnavn());
            RessursImportWriter.Resultat resultat = writer.importer(
                request.testSettId(), request.erstattEksisterende(), lest);
            log.info("Ressursimport fullført: antallRessurserIFil={} antallOpprettet={} antallHoppetOver={} "
                    + "antallTotalt={} erstattEksisterende={} varighetMs={} utfall=ok",
                resultat.antallRessurserIFil(), resultat.antallOpprettet(), resultat.antallHoppetOver(),
                resultat.antallTotalt(), request.erstattEksisterende(),
                Duration.between(start, Instant.now()).toMillis());
            return resultat;
        } catch (ResponseStatusException exception) {
            log.info("Ressursimport avbrutt: utfall=feil varighetMs={}",
                Duration.between(start, Instant.now()).toMillis());
            throw exception;
        } catch (NoSuchElementException exception) {
            log.info("Ressursimport avbrutt: utfall=manglende-testsett varighetMs={}",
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
        log.error("Ressursimport feilet: utfall=uventet-feil exceptionType={}", exception.getClass().getName());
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
