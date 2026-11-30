package no.nav.nom.apps.sfintegrasjon.graphql;


import java.util.List;
import java.util.Map;

public record GraphQlResponse(
    Data data,
    List<Map<String, Object>> errors
) {
    public record Data(List<RessursResultat> ressurser) {}
    public record RessursResultat(RessursResultatResponse ressurs) {}
}
