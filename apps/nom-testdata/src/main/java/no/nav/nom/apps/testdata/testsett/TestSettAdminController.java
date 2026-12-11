package no.nav.nom.apps.testdata.testsett;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.NoSuchElementException;

import static no.nav.nom.apps.testdata.common.SwaggerConfig.BEARER_TOKEN;

@RestController
@RequestMapping("/api/admin/testsett")
public class TestSettAdminController {

    private static final Logger log = LoggerFactory.getLogger(TestSettAdminController.class);

    private final TestSettService testSettService;

    public TestSettAdminController(TestSettService testSettService) {
        this.testSettService = testSettService;
    }

    @Operation(
        description = "Oppretter et nytt testsett. Navn og beskrivelse skal ikke inneholde personopplysninger.",
        security = @SecurityRequirement(name = BEARER_TOKEN)
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Testsett opprettet"),
        @ApiResponse(responseCode = "400", description = "Ugyldig request"),
        @ApiResponse(responseCode = "401", description = "Mangler gyldig token"),
        @ApiResponse(responseCode = "403", description = "Mangler NOM_ADMIN"),
        @ApiResponse(responseCode = "409", description = "Testsett med samme navn finnes")
    })
    @PostMapping
    public ResponseEntity<TestSett> opprett(@RequestBody OpprettTestSettRequest request) {
        Instant start = Instant.now();
        if (request == null || request.navn() == null || request.navn().isBlank()) {
            throw new UgyldigTestSettRequestException();
        }

        TestSett testSett = testSettService.opprett(new TestSett.Data(request.navn(), request.beskrivelse()));
        log.info("Testsett opprettet: testSettId={} utfall=ok varighetMs={}",
            testSett.id(), Duration.between(start, Instant.now()).toMillis());
        return ResponseEntity.created(location(testSett.id())).body(testSett);
    }

    @Operation(
        description = "Henter et testsett med gitt ID.",
        security = @SecurityRequirement(name = BEARER_TOKEN)
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Testsett funnet"),
        @ApiResponse(responseCode = "401", description = "Mangler gyldig token"),
        @ApiResponse(responseCode = "403", description = "Mangler NOM_ADMIN"),
        @ApiResponse(responseCode = "404", description = "Testsettet finnes ikke")
    })
    @GetMapping("/{id}")
    public TestSett hent(@PathVariable long id) {
        return testSettService.hent(id);
    }

    @ExceptionHandler(UgyldigTestSettRequestException.class)
    ResponseEntity<ProblemDetail> ugyldigRequest() {
        return problem(HttpStatus.BAD_REQUEST, "Navn må være satt");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> ugyldigJson() {
        return problem(HttpStatus.BAD_REQUEST, "Forespørselen inneholder ugyldig JSON");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> duplikatNavn() {
        return problem(HttpStatus.CONFLICT, "Testsett med samme navn finnes");
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ProblemDetail> ikkeFunnet() {
        return problem(HttpStatus.NOT_FOUND, "Testsettet finnes ikke");
    }

    private static URI location(long id) {
        return URI.create("/api/admin/testsett/" + id);
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        return ResponseEntity.status(status).body(problem);
    }

    public record OpprettTestSettRequest(String navn, String beskrivelse) {}

    private static final class UgyldigTestSettRequestException extends RuntimeException {}
}
