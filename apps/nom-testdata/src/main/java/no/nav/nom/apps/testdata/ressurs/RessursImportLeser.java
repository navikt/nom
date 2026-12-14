package no.nav.nom.apps.testdata.ressurs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.contract.nom.IdentType;
import no.nav.nom.contract.nom.Sektor;
import no.nav.nom.contract.nom.TelefonType;
import no.nav.nom.contract.nom.Tilknytningtype;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class RessursImportLeser {
    private final JsonMapper jsonMapper;
    private final GcpBucketFileReader bucketFileReader;

    RessursImportLeser(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        this.jsonMapper = jsonMapper.rebuild()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();
        this.bucketFileReader = bucketFileReader;
    }

    public Resultat les(String filnavn) {
        byte[] innhold = bucketFileReader.les(filnavn);
        ImportDokument dokument;
        try {
            dokument = jsonMapper.readValue(innhold, ImportDokument.class);
        } catch (JacksonException exception) {
            throw ugyldigFil();
        }
        if (dokument == null || dokument.data() == null || dokument.data().ressurser() == null
            || dokument.data().ressurser().isEmpty()) {
            throw ugyldigFil();
        }

        LocalDateTime importtid = LocalDateTime.now();
        var ressurser = new ArrayList<RessursState.Data>();
        long hoppetOver = 0;
        for (RessursEntry entry : dokument.data().ressurser()) {
            RessursState.Data ressurs = map(entry, importtid);
            if (ressurs == null) {
                hoppetOver++;
            } else {
                ressurser.add(ressurs);
            }
        }
        return new Resultat(List.copyOf(ressurser), hoppetOver, dokument.data().ressurser().size());
    }

    private static RessursState.Data map(RessursEntry entry, LocalDateTime importtid) {
        if (entry == null || !"OK".equals(entry.code()) || !harVerdi(entry.id())
            || entry.ressurs() == null || !harPaakrevdeFelt(entry.ressurs())) {
            return null;
        }
        ImportRessurs ressurs = entry.ressurs();
        var telefon = ressurs.telefon() == null ? null : ressurs.telefon().stream()
            .filter(item -> item != null && harVerdi(item.nummer()))
            .findFirst().orElse(null);
        String jobbtelefonNummer = telefon == null ? ressurs.primaryTelefon() : telefon.nummer();
        TelefonType jobbtelefonType = telefon == null ? null : telefon.type();
        List<String> fysiskeBrukersteder = ressurs.additionalFysiskeBrukerstederNummer() == null
            ? List.of() : List.copyOf(ressurs.additionalFysiskeBrukerstederNummer());

        return new RessursState.Data(
            0,
            importtid,
            entry.id(),
            ressurs.personident(),
            ressurs.navident(),
            ressurs.gjeldendeSektor(),
            ressurs.fornavn(),
            ressurs.mellomnavn(),
            ressurs.etternavn(),
            jobbtelefonNummer,
            jobbtelefonType,
            ressurs.primaryTelefon(),
            ressurs.sluttdato(),
            ressurs.startdato(),
            ressurs.primaryFysiskBrukersted(),
            fysiskeBrukersteder,
            ressurs.identType(),
            null,
            ressurs.gjeldendeTilknytningtype()
        );
    }

    private static boolean harPaakrevdeFelt(ImportRessurs ressurs) {
        return harVerdi(ressurs.personident()) && harVerdi(ressurs.navident())
            && harVerdi(ressurs.fornavn()) && harVerdi(ressurs.etternavn());
    }

    private static boolean harVerdi(String verdi) {
        return verdi != null && !verdi.isBlank();
    }

    private static ResponseStatusException ugyldigFil() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Importfilen er ugyldig eller inneholder ingen ressurser");
    }

    public record Resultat(List<RessursState.Data> ressurser, long antallHoppetOver, long antallRaderIFil) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportDokument(ImportData data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportData(List<RessursEntry> ressurser) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RessursEntry(String code, String id, ImportRessurs ressurs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportRessurs(
        String personident,
        String navident,
        String fornavn,
        String mellomnavn,
        String etternavn,
        Sektor gjeldendeSektor,
        IdentType identType,
        LocalDate startdato,
        LocalDate sluttdato,
        String primaryTelefon,
        List<Telefon> telefon,
        String primaryFysiskBrukersted,
        List<String> additionalFysiskeBrukerstederNummer,
        Tilknytningtype gjeldendeTilknytningtype
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Telefon(String nummer, TelefonType type) {}
}
