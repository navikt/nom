package no.nav.nom.apps.sfintegrasjon.graphql;

import com.opencsv.CSVWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import no.nav.nom.contract.nom.TelefonType;
import no.nav.nom.contract.nom.api.graphql.Telefon;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static com.opencsv.ICSVWriter.DEFAULT_ESCAPE_CHARACTER;
import static com.opencsv.ICSVWriter.DEFAULT_LINE_END;
import static com.opencsv.ICSVWriter.DEFAULT_QUOTE_CHARACTER;

@Slf4j
@Service
@RequiredArgsConstructor
public class GraphQLService {

    private final NomGraphQLClient nomGraphQLClient;

    public StreamingResponseBody buildCsvOfRessurs() {
        List<NomRessursKontaktInfo> nomRessurKontaktInfos = nomGraphQLClient.getNomRessursStatligeEposter().stream()
            .map(GraphQlResponse.RessursResultat::ressurs)
            .map(ressursResultatResponse -> {
                var telefon = ressursResultatResponse.telefon().stream()
                    .filter(Objects::nonNull)
                    .filter(tlf -> !Objects.equals(tlf.getType(), TelefonType.PRIVAT_TELEFON))
                    .findFirst();

                return new NomRessursKontaktInfo(
                    ressursResultatResponse.navident(),
                    telefon.map(Telefon::getNummer).orElse(null),
                    telefon.map(value -> value.getType().name()).orElse(null),
                    ressursResultatResponse.epost()
                );
            })
            .toList();

        return outputStream -> {
            try (Writer writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
                CSVWriter csvWriter = new CSVWriter(
                    writer,
                    ';',
                    DEFAULT_QUOTE_CHARACTER,
                    DEFAULT_ESCAPE_CHARACTER,
                    DEFAULT_LINE_END
                );
                csvWriter.writeNext(new String[]{"navident", "epost", "telefonnummer", "telefontype"}, false);
                for (NomRessursKontaktInfo kontaktInfo : nomRessurKontaktInfos) {
                    csvWriter.writeNext(new String[]{
                        Objects.toString(kontaktInfo.getNavident(), ""),
                        Objects.toString(kontaktInfo.getEpost(), ""),
                        Objects.toString(kontaktInfo.getTelefonnummer(), ""),
                        Objects.toString(kontaktInfo.getTelefonType(), "")
                    }, false);
                }
                csvWriter.flush();
                if (csvWriter.getException() != null) {
                    throw csvWriter.getException();
                }
            } catch (Exception e) {
                log.error("Feilet å generere CSV stream: {}", e.getMessage(), e);
                throw new RuntimeException(e);
            }
        };
    }
}
