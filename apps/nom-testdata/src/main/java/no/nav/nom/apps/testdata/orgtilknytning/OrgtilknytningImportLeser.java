package no.nav.nom.apps.testdata.orgtilknytning;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.apps.testdata.common.ImportJsonSupport;
import no.nav.nom.contract.nom.Sektor;
import no.nav.nom.contract.nom.Tilknytningtype;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class OrgtilknytningImportLeser extends ImportJsonSupport {
    OrgtilknytningImportLeser(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        super(jsonMapper, bucketFileReader);
    }

    public Resultat les(String filnavn) {
        ImportDokument dokument = read(
            filnavn,
            ImportDokument.class,
            parsed -> parsed.data() == null ? null : parsed.data().ressurser()
        );

        List<OrgtilknytningEntry> entries = dokument.data().ressurser().stream()
            .filter(entry -> entry != null && entry.ressurs() != null
                && entry.ressurs().orgTilknytninger() != null)
            .flatMap(entry -> entry.ressurs().orgTilknytninger().stream()
                .map(tilknytning -> new OrgtilknytningEntry(
                    entry, entry.ressurs().navident(), tilknytning
                )))
            .toList();
        MappedRows<OrgtilknytningState.Data> mapped = mapRows(
            entries, OrgtilknytningImportLeser::map
        );
        return new Resultat(mapped.rows(), mapped.skipped(), entries.size());
    }

    private static OrgtilknytningState.Data map(OrgtilknytningEntry entry, LocalDateTime importtid) {
        RessursEntry ressursEntry = entry.ressursEntry();
        ImportOrgtilknytning tilknytning = entry.tilknytning();
        if (!"OK".equals(ressursEntry.code()) || !hasValue(ressursEntry.id())
            || !hasValue(entry.navident()) || tilknytning == null
            || tilknytning.orgEnhet() == null || !hasValue(tilknytning.orgEnhet().id())) {
            return null;
        }
        List<String> fysiskeBrukersteder = tilknytning.additionalFysiskeBrukerstederNummer() == null
            ? List.of() : List.copyOf(tilknytning.additionalFysiskeBrukerstederNummer());
        return new OrgtilknytningState.Data(
            0,
            importtid,
            ressursEntry.id(),
            entry.navident(),
            tilknytning.orgEnhet().id(),
            tilknytning.sektor(),
            Boolean.TRUE.equals(tilknytning.erDagligOppfolging()),
            tilknytning.gyldigFom(),
            tilknytning.gyldigTom(),
            tilknytning.tilknytningType(),
            tilknytning.primaryFysiskBrukersted(),
            fysiskeBrukersteder,
            null,
            null
        );
    }

    public record Resultat(
        List<OrgtilknytningState.Data> orgtilknytninger,
        long antallHoppetOver,
        long antallRaderIFil
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportDokument(ImportData data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportData(List<RessursEntry> ressurser) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RessursEntry(String code, String id, ImportRessurs ressurs) {}

    record OrgtilknytningEntry(
        RessursEntry ressursEntry,
        String navident,
        ImportOrgtilknytning tilknytning
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportRessurs(String navident, List<ImportOrgtilknytning> orgTilknytninger) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportOrgtilknytning(
        OrgEnhet orgEnhet,
        LocalDate gyldigFom,
        LocalDate gyldigTom,
        Boolean erDagligOppfolging,
        Sektor sektor,
        Tilknytningtype tilknytningType,
        String primaryFysiskBrukersted,
        List<String> additionalFysiskeBrukerstederNummer
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrgEnhet(String id) {}
}
