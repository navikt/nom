package no.nav.nom.apps.sfintegrasjon.graphql;

import com.opencsv.bean.StatefulBeanToCsv;
import com.opencsv.bean.StatefulBeanToCsvBuilder;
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
                StatefulBeanToCsv<NomRessursKontaktInfo> beanToCsv = new StatefulBeanToCsvBuilder<NomRessursKontaktInfo>(writer)
                    .build();
                beanToCsv.write(nomRessurKontaktInfos);
            } catch (Exception e) {
                log.error("Feilet å generere CSV stream: {}", e.getMessage(), e);
                throw new RuntimeException(e);
            }
        };
    }
}
