package no.nav.nom.apps.testdata.orgenhet;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.github.f4b6a3.ulid.UlidCreator;
import no.nav.nom.apps.testdata.common.GcpBucketFileReader;
import no.nav.nom.contract.nom.NomNivaa;
import no.nav.nom.contract.nom.OrgEnhetsType;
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
public class OrgenhetImportLeser {

    private final JsonMapper jsonMapper;
    private final GcpBucketFileReader bucketFileReader;

    OrgenhetImportLeser(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        this.jsonMapper = jsonMapper.rebuild()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();
        this.bucketFileReader = bucketFileReader;
    }

    public List<OrgenhetState.Data> les(String filnavn) {
        byte[] innhold = bucketFileReader.les(filnavn);
        ImportDokument dokument;
        try {
            dokument = jsonMapper.readValue(innhold, ImportDokument.class);
        } catch (JacksonException exception) {
            // Parserfeil kan inneholde filinnhold, inkludert ignorerte lederdata.
            throw ugyldigFil();
        }
        if (dokument == null || dokument.data() == null || dokument.data().orgEnheter() == null
            || dokument.data().orgEnheter().isEmpty()) {
            throw ugyldigFil();
        }

        LocalDateTime importtid = LocalDateTime.now();
        var enheter = new ArrayList<OrgenhetState.Data>(dokument.data().orgEnheter().size());
        for (OrgEnhetEntry entry : dokument.data().orgEnheter()) {
            if (entry == null || entry.orgEnhet() == null || !harVerdi(entry.orgEnhet().id())) {
                throw ugyldigFil();
            }
            ImportOrgEnhet enhet = entry.orgEnhet();
            AgressoInfo agresso = enhet.agressoInfo();
            String agressoId = agresso == null ? null : agresso.agressoId();
            String agressoOrgNiv = agresso == null ? null : agresso.agressoOrgNiv();
            String uniqueAgressoId = harVerdi(agressoId) && harVerdi(enhet.navn()) && harVerdi(agressoOrgNiv)
                ? agressoId + "-" + enhet.navn() + "-" + agressoOrgNiv : null;
            enheter.add(new OrgenhetState.Data(
                0, importtid, "orgEnhet-" + UlidCreator.getUlid(), enhet.id(), enhet.navn(),
                enhet.gyldigFom(), enhet.gyldigTom(), enhet.orgEnhetsType(), enhet.nomNivaa(),
                uniqueAgressoId, agressoId, agressoOrgNiv,
                agresso == null ? null : agresso.agressoOrgenhetType(),
                enhet.tilgangsenhetId(), enhet.kostnadsstedId()
            ));
        }
        return List.copyOf(enheter);
    }

    private static boolean harVerdi(String verdi) {
        return verdi != null && !verdi.isBlank();
    }

    private static ResponseStatusException ugyldigFil() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Importfilen er ugyldig eller inneholder ingen enheter");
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
