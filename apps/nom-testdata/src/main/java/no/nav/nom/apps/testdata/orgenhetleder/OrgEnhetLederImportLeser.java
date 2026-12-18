package no.nav.nom.apps.testdata.orgenhetleder;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.apps.testdata.common.ImportJsonSupport;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Component
public class OrgEnhetLederImportLeser extends ImportJsonSupport {
    OrgEnhetLederImportLeser(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        super(jsonMapper, bucketFileReader);
    }

    public Resultat les(String filnavn) {
        ImportDokument dokument = read(
            filnavn,
            ImportDokument.class,
            parsed -> parsed.data() == null ? null : parsed.data().orgEnheter()
        );
        List<LederEntry> entries = dokument.data().orgEnheter().stream()
            .filter(entry -> entry != null && entry.orgEnhet() != null && entry.orgEnhet().ledere() != null)
            .flatMap(entry -> entry.orgEnhet().ledere().stream()
                .map(leder -> new LederEntry(entry.orgEnhet().id(), leder)))
            .toList();
        MappedRows<OrgEnhetLederState.Data> mapped = mapRows(entries, OrgEnhetLederImportLeser::map);
        return new Resultat(mapped.rows(), mapped.skipped(), entries.size());
    }

    private static OrgEnhetLederState.Data map(LederEntry entry, LocalDateTime importtid) {
        ImportLeder leder = entry.leder();
        if (!hasValue(entry.orgEnhetId()) || leder == null || leder.ressurs() == null
            || !hasValue(leder.ressurs().navident())
            || !gyldigPeriode(leder.gyldigFom(), leder.gyldigTom())) {
            return null;
        }
        return new OrgEnhetLederState.Data(
            0,
            importtid,
            "orgenhet-leder-" + UUID.randomUUID(),
            leder.ressurs().navident(),
            entry.orgEnhetId(),
            leder.gyldigFom(),
            leder.gyldigTom(),
            null
        );
    }

    private static boolean gyldigPeriode(LocalDate fom, LocalDate tom) {
        return fom == null || tom == null || !tom.isBefore(fom);
    }

    public record Resultat(
        List<OrgEnhetLederState.Data> ledere,
        long antallHoppetOver,
        long antallRaderIFil
    ) {}

    record LederEntry(String orgEnhetId, ImportLeder leder) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportDokument(ImportData data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportData(List<OrgEnhetEntry> orgEnheter) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrgEnhetEntry(ImportOrgEnhet orgEnhet) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportOrgEnhet(String id, List<ImportLeder> ledere) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportLeder(LocalDate gyldigFom, LocalDate gyldigTom, ImportRessurs ressurs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportRessurs(String navident) {}
}
