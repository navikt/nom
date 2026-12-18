package no.nav.nom.apps.api.orgenhet.eventsourcing.producer.commands;

import no.nav.nom.contract.nom.eventsource.InputMetadata;

import java.time.LocalDate;
import java.util.Objects;

public record KorrigerGyldigTom(
    String id,
    LocalDate gyldigTom,
    InputMetadata inputMetadata
) {
    public KorrigerGyldigTom {
        Objects.requireNonNull(id, "KorrigerGyldigTom id must not be null");
        if (id.isBlank()) {
            throw new IllegalArgumentException("KorrigerGyldigTom id must not be blank");
        }
    }
}
