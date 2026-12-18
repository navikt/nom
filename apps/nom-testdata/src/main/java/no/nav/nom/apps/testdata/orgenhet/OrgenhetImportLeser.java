package no.nav.nom.apps.testdata.orgenhet;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.github.f4b6a3.ulid.UlidCreator;
import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.apps.testdata.common.ImportJsonSupport;
import no.nav.nom.contract.nom.NomNivaa;
import no.nav.nom.contract.nom.OrgEnhetsType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class OrgenhetImportLeser extends ImportJsonSupport {
    OrgenhetImportLeser(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        super(jsonMapper, bucketFileReader);
    }

    public List<OrgenhetState.Data> les(String filnavn) {
        ImportDokument dokument = read(
            filnavn,
            ImportDokument.class,
            parsed -> parsed.data() == null ? null : parsed.data().orgEnheter()
        );

        return mapRows(dokument.data().orgEnheter(), OrgenhetImportLeser::map).rows();
    }

    private static OrgenhetState.Data map(OrgEnhetEntry entry, LocalDateTime importtid) {
        if (entry == null || entry.orgEnhet() == null || !hasValue(entry.orgEnhet().id())) {
            throw invalidFile();
        }
        ImportOrgEnhet enhet = entry.orgEnhet();
        AgressoInfo agresso = enhet.agressoInfo();
        String agressoId = agresso == null ? null : agresso.agressoId();
        String agressoOrgNiv = agresso == null ? null : agresso.agressoOrgNiv();
        String uniqueAgressoId = hasValue(agressoId) && hasValue(enhet.navn()) && hasValue(agressoOrgNiv)
            ? agressoId + "-" + enhet.navn() + "-" + agressoOrgNiv : null;
        return new OrgenhetState.Data(
            0, importtid, "orgEnhet-" + UlidCreator.getUlid(), enhet.id(), enhet.navn(),
            enhet.gyldigFom(), enhet.gyldigTom(), enhet.orgEnhetsType(), enhet.nomNivaa(),
            uniqueAgressoId, agressoId, agressoOrgNiv,
            agresso == null ? null : agresso.agressoOrgenhetType(),
            enhet.tilgangsenhetId(), enhet.kostnadsstedId()
        );
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportDokument(ImportData data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportData(List<OrgEnhetEntry> orgEnheter) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrgEnhetEntry(ImportOrgEnhet orgEnhet) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ImportOrgEnhet(
        String id,
        String navn,
        LocalDate gyldigFom,
        LocalDate gyldigTom,
        OrgEnhetsType orgEnhetsType,
        NomNivaa nomNivaa,
        String tilgangsenhetId,
        String kostnadsstedId,
        AgressoInfo agressoInfo
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record AgressoInfo(String agressoId, String agressoOrgenhetType, String agressoOrgNiv) {}
}
