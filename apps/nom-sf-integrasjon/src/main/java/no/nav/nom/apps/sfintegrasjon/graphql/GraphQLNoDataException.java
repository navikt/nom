package no.nav.nom.apps.sfintegrasjon.graphql;

public class GraphQLNoDataException extends RuntimeException {
    public GraphQLNoDataException(String message) {
        super(message);
    }
}
