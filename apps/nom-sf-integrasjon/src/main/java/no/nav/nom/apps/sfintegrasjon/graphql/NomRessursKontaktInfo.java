package no.nav.nom.apps.sfintegrasjon.graphql;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class NomRessursKontaktInfo {
    private String navident;
    private String telefonnummer;
    private String telefonType;
    private String epost;
}
