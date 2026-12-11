package no.nav.nom.apps.testdata.common;

import com.nimbusds.jose.JOSEObjectType;
import no.nav.security.mock.oauth2.MockOAuth2Server;
import no.nav.security.mock.oauth2.token.DefaultOAuth2TokenCallback;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MockOAuthTokens {

    public static final String ISSUER_ID = "test-issuer";
    public static final String AUDIENCE = "testdata-client";
    public static final String ADMIN_GROUP = "9e0e2958-df7a-4376-83f3-9bcbec1f2650";

    private static final long DEFAULT_EXPIRY_SECONDS = 300;

    private final MockOAuth2Server server;

    public MockOAuthTokens(MockOAuth2Server server) {
        this.server = server;
    }

    public String adminBearerToken() {
        return bearerToken(Map.of());
    }

    public String nonAdminBearerToken() {
        return bearerToken(Map.of("groups", List.of("other-group")));
    }

    public String bearerToken(Map<String, Object> overrides) {
        return "Bearer " + token(changes(overrides), ISSUER_ID, List.of(AUDIENCE), DEFAULT_EXPIRY_SECONDS);
    }

    public String token(Map<String, Object> claims, String issuerId, List<String> audiences, long expirySeconds) {
        String clientId = claims.get("azp") instanceof String azp ? azp : "clientId";
        return server.issueToken(
                issuerId,
                clientId,
                new DefaultOAuth2TokenCallback(issuerId, "synthetic-user", JOSEObjectType.JWT.getType(),
                        audiences, claims, expirySeconds)
        ).serialize();
    }

    public String tokenSignedWithDifferentIssuerKey() {
        return server.issueToken(
                "other-signing-key",
                "clientId",
                new DefaultOAuth2TokenCallback(ISSUER_ID, "synthetic-user", JOSEObjectType.JWT.getType(),
                        List.of(AUDIENCE), defaultClaims(), DEFAULT_EXPIRY_SECONDS)
        ).serialize();
    }

    public static Map<String, Object> changes(Map<String, Object> overrides) {
        Map<String, Object> claims = defaultClaims();
        overrides.forEach((key, value) -> {
            if (value == null) {
                claims.remove(key);
            } else {
                claims.put(key, value);
            }
        });
        return claims;
    }

    public static Map<String, Object> defaultClaims() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("oid", "synthetic-object-id");
        claims.put("idtyp", "user");
        claims.put("azp", "admin-web-client");
        claims.put("scp", "defaultaccess");
        claims.put("groups", List.of(ADMIN_GROUP));
        long now = Instant.now().getEpochSecond();
        claims.put("iat", now - 5);
        claims.put("nbf", now - 5);
        return claims;
    }
}
