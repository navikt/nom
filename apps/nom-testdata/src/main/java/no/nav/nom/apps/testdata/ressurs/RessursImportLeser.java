package no.nav.nom.apps.testdata.ressurs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.apps.testdata.common.ImportJsonSupport;
import no.nav.nom.contract.nom.IdentType;
import no.nav.nom.contract.nom.Sektor;
import no.nav.nom.contract.nom.TelefonType;
import no.nav.nom.contract.nom.Tilknytningtype;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class RessursImportLeser extends ImportJsonSupport {
    RessursImportLeser(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        super(jsonMapper, bucketFileReader);
    }

    public Resultat les(String filnavn) {
        ImportDokument dokument = read(
            filnavn,
            ImportDokument.class,
            parsed -> parsed.data() == null ? null : parsed.data().ressurser()
        );

        MappedRows<RessursState.Data> mapped = mapRows(
            dokument.data().ressurser(), RessursImportLeser::map
        );
        return new Resultat(mapped.rows(), mapped.skipped(), dokument.data().ressurser().size());
    }

    private static RessursState.Data map(RessursEntry entry, LocalDateTime importtid) {
        if (entry == null || !"OK".equals(entry.code()) || !hasValue(entry.id())
            || entry.ressurs() == null || !harPaakrevdeFelt(entry.ressurs())) {
            return null;
        }
        ImportRessurs ressurs = entry.ressurs();
        var telefon = ressurs.telefon() == null ? null : ressurs.telefon().stream()
            .filter(item -> item != null && hasValue(item.nummer()))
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
        return hasValue(ressurs.personident()) && hasValue(ressurs.navident())
            && hasValue(ressurs.fornavn()) && hasValue(ressurs.etternavn());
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
