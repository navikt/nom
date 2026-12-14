package no.nav.nom.libs.gql;

import graphql.execution.DataFetcherResult;
import graphql.schema.DataFetchingEnvironment;
import no.nav.nom.contract.nom.api.graphql.LederOrgEnhet;
import no.nav.nom.contract.nom.api.graphql.OrgEnhet;
import no.nav.nom.contract.nom.api.graphql.OrgEnhetResult;
import no.nav.nom.contract.nom.api.graphql.OrgEnhetSide;
import no.nav.nom.contract.nom.api.graphql.OrgEnhetsKobling;
import no.nav.nom.contract.nom.api.graphql.OrgEnhetsLeder;
import no.nav.nom.contract.nom.api.graphql.OrgTilknytning;
import no.nav.nom.contract.nom.api.graphql.Organisering;
import no.nav.nom.contract.nom.api.graphql.OrganiseringRetning;
import no.nav.nom.contract.nom.api.graphql.PeriodiskUtvalgArg;
import no.nav.nom.contract.nom.api.graphql.Ressurs;
import no.nav.nom.contract.nom.api.graphql.RessursLeder;
import no.nav.nom.contract.nom.api.graphql.RessursOrgTilknytning;
import no.nav.nom.contract.nom.api.graphql.RessursResult;
import no.nav.nom.contract.nom.api.graphql.RessursSide;
import no.nav.nom.libs.gql.projections.OrgEnhetSearch;
import no.nav.nom.libs.gql.projections.OrgEnhetSearchFilter;
import no.nav.nom.libs.gql.projections.OrgEnheterSearch;
import no.nav.nom.libs.gql.projections.OrgEnheterSearchFilter;
import no.nav.nom.libs.gql.projections.Pagineringsparametre;
import no.nav.nom.libs.gql.projections.RessursSearch;
import no.nav.nom.libs.gql.projections.RessursSearchFilter;
import no.nav.nom.libs.gql.projections.RessurserSearch;
import no.nav.nom.libs.gql.projections.RessurserSearchFilter;
import no.nav.nom.libs.gql.resolvers.LederResolver;
import no.nav.nom.libs.gql.resolvers.OrgEnhetResolver;
import no.nav.nom.libs.gql.resolvers.OrganiseringResolver;
import no.nav.nom.libs.gql.resolvers.OrgtilknytningResolver;
import no.nav.nom.libs.gql.resolvers.RessursResolver;
import no.nav.nom.libs.gql.resolvers.SearchResolver;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static java.util.Objects.isNull;

public abstract class AbstractNomGraphQlController implements NomGraphQlControllerInterface {

    private final OrgEnhetResolver orgEnhetResolver;
    private final OrgtilknytningResolver orgtilknytningResolver;
    private final OrganiseringResolver organiseringResolver;
    private final LederResolver lederResolver;

    private final RessursResolver ressursResolver;
    private final SearchResolver searchResolver;

    private final NomGraphqlSupportInterface graphqlSupport;

    public AbstractNomGraphQlController(
        OrgEnhetResolver orgEnhetResolver,
        OrgtilknytningResolver orgtilknytningResolver,
        OrganiseringResolver organiseringResolver,
        LederResolver lederResolver,
        RessursResolver ressursResolver,
        SearchResolver searchResolver,
        NomGraphqlSupportInterface graphqlSupportInterface
    ) {
        this.orgEnhetResolver = orgEnhetResolver;
        this.orgtilknytningResolver = orgtilknytningResolver;
        this.organiseringResolver = organiseringResolver;
        this.lederResolver = lederResolver;
        this.ressursResolver = ressursResolver;
        this.searchResolver = searchResolver;
        this.graphqlSupport = graphqlSupportInterface;
    }

    @QueryMapping("orgEnhet")
    @Override
    public Optional<OrgEnhet> orgEnhet(@Argument("where") OrgEnhetSearch orgEnhetSearch, DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        return orgEnhetResolver.orgEnhet(orgEnhetSearch);
    }

    @QueryMapping("orgEnheter")
    @Override
    public List<OrgEnhetResult> orgEnheter(@Argument("where") OrgEnheterSearch orgEnheterSearch,
                                           @Argument("filter") OrgEnheterSearchFilter orgEnheterSearchFilter,
                                           DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        orgEnheterSearch = orgEnheterSearch == null ? OrgEnheterSearch.EMPTY_SEARCH : orgEnheterSearch;
        orgEnheterSearchFilter = orgEnheterSearchFilter == null ? OrgEnheterSearchFilter.ALLE : orgEnheterSearchFilter;
        return orgEnhetResolver.orgEnheter(orgEnheterSearch, orgEnheterSearchFilter);
    }

    @QueryMapping("orgEnheterPaginert")
    @Override
    public OrgEnhetSide orgEnheterPaginert(@Argument("filter") OrgEnheterSearchFilter orgEnheterSearchFilter,
                                           @Argument("paginering") Pagineringsparametre paginering,
                                           DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        var filter = orgEnheterSearchFilter == null ? OrgEnheterSearchFilter.ALLE : orgEnheterSearchFilter;
        var pagineringsparametre = paginering == null ? Pagineringsparametre.DEFAULT : paginering;
        return orgEnhetResolver.orgEnheterPaginert(filter, pagineringsparametre);
    }

    @SchemaMapping(typeName = "OrgEnhet", field = "organiseringer")
    @Override
    public List<Organisering> organisering(
        OrgEnhet orgEnhet,
        @Argument("retning") OrganiseringRetning retning,
        @Argument("utvalg") PeriodiskUtvalgArg periodiskUtvalg,
        DataFetchingEnvironment environment
    ) {
        return organiseringResolver.organiseringer(orgEnhet, retning, periodiskUtvalg);
    }

    @SchemaMapping(typeName = "OrgEnhet", field = "ledere")
    @Override
    public List<OrgEnhetsLeder> leder(OrgEnhet orgEnhet, @Argument("utvalg") PeriodiskUtvalgArg periodiskUtvalg, DataFetchingEnvironment environment) {
        return lederResolver.leder(orgEnhet, periodiskUtvalg);
    }

    @SchemaMapping(typeName = "OrgEnhet", field = "remedyEnhetId")
    @Override
    public String remedyEnhetId(OrgEnhet orgEnhet, DataFetchingEnvironment environment) {
        return graphqlSupport.remedyEnhetId(orgEnhet.getId());
    }


    @SchemaMapping(typeName = "OrgEnhet", field = "orgTilknytninger")
    @Override
    public List<OrgTilknytning> orgTilknytninger(OrgEnhet orgEnhet, @Argument("utvalg") PeriodiskUtvalgArg periodiskUtvalg, DataFetchingEnvironment environment) {
        return orgtilknytningResolver.orgtilknytninger(orgEnhet, periodiskUtvalg);
    }


    @SchemaMapping(typeName = "Organisering", field = "orgEnhet")
    @Override
    public OrgEnhet orgEnhet(Organisering organisering, DataFetchingEnvironment environment) {
        return orgEnhetResolver.orgEnhet(organisering);
    }


    @QueryMapping("ressurs")
    @Override
    public Optional<Ressurs> ressurs(@Argument("where") RessursSearch search, DataFetchingEnvironment environment) {
        // Using @Argument("where") to tell Spring to bind the RessursSearch projected payload on the values below the "where" key.
        graphqlSupport.count(environment);
        return ressursResolver.ressurs(search);
    }

    @QueryMapping("ressurser")
    @Override
    public List<RessursResult> ressurser(@Argument("where") RessurserSearch ressurserSearch,
                                         @Argument("filter") RessurserSearchFilter ressurserSearchFilter,
                                         DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        ressurserSearch = ressurserSearch == null ? RessurserSearch.EMPTY_SEARCH : ressurserSearch;
        ressurserSearchFilter = ressurserSearchFilter == null ? RessurserSearchFilter.ALLE : ressurserSearchFilter;
        return ressursResolver.ressurser(ressurserSearch, ressurserSearchFilter);
    }

    @QueryMapping("ressurserPaginert")
    @Override
    public RessursSide ressurserPaginert(@Argument("filter") RessurserSearchFilter ressurserSearchFilter,
                                         @Argument("paginering") Pagineringsparametre paginering,
                                         DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        var filter = ressurserSearchFilter == null ? RessurserSearchFilter.ALLE : ressurserSearchFilter;
        var pagineringsparametre = paginering == null ? Pagineringsparametre.DEFAULT : paginering;
        return ressursResolver.ressurserPaginert(filter, pagineringsparametre);
    }

    @SchemaMapping(typeName = "Ressurs", field = "orgTilknytninger")
    @Override
    public List<RessursOrgTilknytning> orgTilknytninger(
        Ressurs ressurs,
        @Argument("utvalg") PeriodiskUtvalgArg periodiskUtvalg,
        DataFetchingEnvironment environment
    ) {
        return orgtilknytningResolver.getOrgTilknytningerForRessurs(ressurs, periodiskUtvalg);
    }

    @SchemaMapping(typeName = "Ressurs", field = "lederFor")
    @Override
    public List<LederOrgEnhet> lederFor(Ressurs ressurs, @Argument("utvalg") PeriodiskUtvalgArg periodiskUtvalg, DataFetchingEnvironment environment) {
        return lederResolver.lederFor(ressurs, periodiskUtvalg);
    }

    @SchemaMapping(typeName = "Ressurs", field = "ledere")
    @Override
    public List<RessursLeder> ledere(
        Ressurs ressurs,
        @Argument("utvalg") PeriodiskUtvalgArg periodiskUtvalg,
        @Argument("kunDagligOppfolging") Boolean kunDagligOppfolging,
        DataFetchingEnvironment environment
    ) {
        return lederResolver.ledere(ressurs.getNavident(), periodiskUtvalg, Boolean.TRUE.equals(kunDagligOppfolging));
    }

    @BatchMapping(typeName = "Ressurs", field = "epost")
    @Override
    public Mono<Map<Ressurs, DataFetcherResult<String>>> epost(List<Ressurs> ressurser) {
        return Mono.fromSupplier(() -> graphqlSupport.epost(ressurser));
    }
    @QueryMapping("search")
    @Override
    public List<Object> search(
        @Argument("term") String term,
        @Argument("ressursFilter") RessursSearchFilter ressursFilter,
        @Argument("orgEnhetFilter") OrgEnhetSearchFilter orgEnhetFilter,
        DataFetchingEnvironment environment
    ) {
        graphqlSupport.count(environment);
        var ressurs = isNull(ressursFilter) ? RessursSearchFilter.alle() : ressursFilter;
        var orgenhet = isNull(orgEnhetFilter) ? OrgEnhetSearchFilter.alle() : orgEnhetFilter;
        return searchResolver.search(term, ressurs, orgenhet);
    }

    @QueryMapping("searchRessurs")
    @Override
    public List<Ressurs> searchRessurs(@Argument("term") String term, @Argument("filter") RessursSearchFilter filter, DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        var searchFilter = isNull(filter) ? RessursSearchFilter.alle() : filter;
        return searchResolver.searchRessurs(term, searchFilter);
    }

    @QueryMapping("searchOrgEnhet")
    @Override
    public List<OrgEnhet> searchOrgEnhet(@Argument("term") String term, @Argument("filter") OrgEnhetSearchFilter filter, DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        var searchFilter = isNull(filter) ? OrgEnhetSearchFilter.alle() : filter;
        return searchResolver.searchOrgenhet(term, searchFilter);
    }

    /*

        deprecations below

     */

    @Deprecated(forRemoval = true)
    @QueryMapping("organisasjonsenhet")
    @Override
    public Optional<OrgEnhet> organisasjonsenhet(
        @Argument("where") OrgEnhetSearch orgEnhetSearch,
        DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        return orgEnhet(orgEnhetSearch, environment);
    }

    @Deprecated(forRemoval = true)
    @QueryMapping("organisasjonsenheter")
    @Override
    public List<OrgEnhetResult> organisasjonsenheter(@Argument("where") OrgEnheterSearch orgEnheterSearch, DataFetchingEnvironment environment) {
        graphqlSupport.count(environment);
        return orgEnheter(orgEnheterSearch, OrgEnheterSearchFilter.ALLE, environment);
    }

    @Deprecated
    @SchemaMapping(typeName = "OrgEnhet", field = "leder")
    @Override
    public List<OrgEnhetsLeder> leder(OrgEnhet orgEnhet, DataFetchingEnvironment environment) {
        return lederResolver.leder(orgEnhet, PeriodiskUtvalgArg.AKTIVE);
    }

    @Deprecated
    @SchemaMapping(typeName = "OrgEnhet", field = "koblinger")
    @Override
    public List<OrgEnhetsKobling> koblinger(OrgEnhet orgEnhet, DataFetchingEnvironment environment) {
        return orgtilknytningResolver.koblinger(orgEnhet);
    }

    @Deprecated
    @SchemaMapping(typeName = "Ressurs", field = "orgTilknytning")
    @Override
    public List<RessursOrgTilknytning> orgTilknytning(Ressurs ressurs, DataFetchingEnvironment environment) {
        return this.orgTilknytninger(ressurs,PeriodiskUtvalgArg.AKTIVE, environment);
    }

}
