package no.nav.nom.apps.testdata.organisering;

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
public class OrganiseringImportLeser extends ImportJsonSupport {
    OrganiseringImportLeser(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        super(jsonMapper, bucketFileReader);
    }

    public Resultat les(String filnavn) {
        ImportDokument dokument = read(
            filnavn,
            ImportDokument.class,
            parsed -> parsed.data() == null ? null : parsed.data().orgEnheter()
        );
        List<OrganiseringEntry> entries = dokument.data().orgEnheter().stream()
            .filter(entry -> entry != null && entry.orgEnhet() != null
                && entry.orgEnhet().overEnhet() != null)
            .flatMap(entry -> entry.orgEnhet().overEnhet().stream()
                .map(overEnhet -> new OrganiseringEntry(entry.orgEnhet(), overEnhet)))
            .toList();
        MappedRows<OrganiseringState.Data> mapped = mapRows(entries, OrganiseringImportLeser::map);
        return new Resultat(mapped.rows(), mapped.skipped(), entries.size());
    }

    private static OrganiseringState.Data map(OrganiseringEntry entry, LocalDateTime importtid) {
        ImportOrgEnhet orgEnhet = entry.orgEnhet();
        ImportOverEnhet overEnhet = entry.overEnhet();
        if (overEnhet == null || overEnhet.orgEnhet() == null
            || !hasValue(orgEnhet.id()) || !hasValue(orgEnhet.navn())
            || !hasValue(overEnhet.orgEnhet().id()) || !hasValue(overEnhet.orgEnhet().navn())
            || orgEnhet.id().equals(overEnhet.orgEnhet().id())
            || !gyldigPeriode(overEnhet.gyldigFom(), overEnhet.gyldigTom())) {
            return null;
        }
        return new OrganiseringState.Data(
            0,
            importtid,
            "organisering-" + UUID.randomUUID(),
            orgEnhet.id(),
            orgEnhet.navn(),
            overEnhet.orgEnhet().id(),
            overEnhet.orgEnhet().navn(),
            overEnhet.gyldigFom(),
            overEnhet.gyldigTom()
        );
    }

    private static boolean gyldigPeriode(LocalDate fom, LocalDate tom) {
        return fom == null || tom == null || !tom.isBefore(fom);
    }

    public record Resultat(
        List<OrganiseringState.Data> organiseringer,
        long antallHoppetOver,
        long antallRaderIFil
    ) {}

    record OrganiseringEntry(ImportOrgEnhet orgEnhet, ImportOverEnhet overEnhet) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportDokument(ImportData data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportData(List<OrgEnhetEntry> orgEnheter) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrgEnhetEntry(ImportOrgEnhet orgEnhet) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportOrgEnhet(String id, String navn, List<ImportOverEnhet> overEnhet) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportOverEnhet(
        OverOrgEnhet orgEnhet,
        LocalDate gyldigFom,
        LocalDate gyldigTom
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OverOrgEnhet(String id, String navn) {}
}
