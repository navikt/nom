package no.nav.nom.apps.sfintegrasjon.graphql;

import no.nav.nom.contract.nom.api.graphql.Telefon;

import java.util.List;

public record RessursResultatResponse(
    String navident,
    List<Telefon> telefon,
    String epost
) {
}
