package no.nav.nom.contract.nom.eventsource;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

public class KorrigerGyldigTomEventV1 extends OrgEnhetEvent {
    @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
    public KorrigerGyldigTomEventV1(
        @JsonProperty("fid") String fid,
        @JsonProperty("data") KorrigerGyldigTomEventV1.KorrigerGyldigTomEventData data,
        @JsonProperty("metadata") Event.Metadata metadata
    ) {
        super(fid, data, metadata, null);
    }

    @JsonIgnore
    public KorrigerGyldigTomEventV1(String fid, KorrigerGyldigTomEventV1.KorrigerGyldigTomEventData data, InputMetadata metadata) {
        this(fid, data, Event.Metadata.from(metadata));
    }

    public record KorrigerGyldigTomEventData(
        String id,
        LocalDate gyldigTom
    ) implements OrgEnhetEvent.Data {}
}
