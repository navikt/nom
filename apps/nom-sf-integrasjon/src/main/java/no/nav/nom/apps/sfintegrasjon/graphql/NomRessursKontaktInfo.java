package no.nav.nom.apps.sfintegrasjon.graphql;

import com.opencsv.bean.CsvBindByName;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class NomRessursKontaktInfo {
    @CsvBindByName
    private String navident;
    @CsvBindByName
    private String telefonnummer;
    @CsvBindByName
    private String telefonType;
    @CsvBindByName
    private String epost;
}
