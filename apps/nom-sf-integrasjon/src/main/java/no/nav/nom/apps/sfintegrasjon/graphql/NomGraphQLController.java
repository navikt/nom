package no.nav.nom.apps.sfintegrasjon.graphql;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import no.nav.nom.apps.sfintegrasjon.config.OpenApiConfig;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@Tag(name = "NOM API", description = "Endpoints for data extraction from NOM GraphQL")
@PreAuthorize("hasAnyAuthority('ADMIN', 'ZALARIS')")
@RestController
@RequestMapping("/api/v1/zalaris/nom-data")
@RequiredArgsConstructor
public class NomGraphQLController {

    private final GraphQLService graphQLService;

    @Operation(
        description = "Generate CSV for email and phone data",
        security = @SecurityRequirement(name = OpenApiConfig.BEARER_TOKEN)
    )
    @PostMapping("/phone-and-email")
    public ResponseEntity<StreamingResponseBody> downloadPhoneAndEmail() {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=nom-ansatte-epost-og-telefon.csv")
            .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
            .body(graphQLService.buildCsvOfRessurs());
    }
}
