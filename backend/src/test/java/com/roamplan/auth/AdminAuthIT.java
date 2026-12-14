package com.roamplan.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.roamplan.IntegrationTest;
import com.roamplan.TestConstants;
import com.roamplan.TestGoogleTokens;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

/** /api/admin/** accepts only valid ID tokens of allow-listed accounts; everything else stays public. */
class AdminAuthIT extends IntegrationTest {

    private static final String ADMIN = TestConstants.ADMIN_EMAIL; // allow-listed with other casing and spaces

    private Response me(String token) {
        return get("/api/admin/me", "Authorization", "Bearer " + token);
    }

    @Test
    void adminSeesTheirOwnProfile() {
        Response r = me(TestGoogleTokens.token(ADMIN.toUpperCase(java.util.Locale.ROOT)));

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("email").asString()).isEqualTo(ADMIN.toUpperCase(java.util.Locale.ROOT));
        assertThat(r.body().get("name").asString()).isEqualTo(TestConstants.PERSON_NAME);
    }

    @Test
    void secondAllowListedAccountIsAlsoAdmin() {
        assertThat(me(TestGoogleTokens.token(TestConstants.SECOND_ADMIN_EMAIL)).status()).isEqualTo(200);
    }

    @Test
    void signedInButNotAllowListedIsForbidden() {
        assertThat(me(TestGoogleTokens.token(TestConstants.NON_ADMIN_EMAIL)).status()).isEqualTo(403);
    }

    @Test
    void missingOrMalformedTokenIsUnauthorized() {
        Response none = get("/api/admin/me");

        assertThat(none.status()).isEqualTo(401);
        assertThat(none.headers().get("www-authenticate")).anyMatch(h -> h.startsWith("Bearer"));
        assertThat(me("not-a-jwt").status()).isEqualTo(401);
        assertThat(get("/api/admin/me", "Authorization", TestConstants.basicAuthorizationHeader()).status()).isEqualTo(401);
    }

    @Test
    void invalidTokensAreRejectedEvenForAnAdminEmail() {
        assertThat(me(TestGoogleTokens.signedWithOtherKey(ADMIN)).status()).as("forged signature").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.audience(TestConstants.OTHER_CLIENT_ID))).status())
                .as("issued for another site").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.issuer(TestConstants.OTHER_ISSUER))).status())
                .as("issuer not accepted").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.claim("email_verified", false))).status())
                .as("unverified email").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c
                .issueTime(Date.from(Instant.now().minusSeconds(7200)))
                .expirationTime(Date.from(Instant.now().minusSeconds(3600))))).status())
                .as("expired").isEqualTo(401);
    }

    @Test
    void bareHostIssuerFromTheConfiguredListIsAccepted() {
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.issuer(TestConstants.SHORT_ISSUER))).status()).isEqualTo(200);
    }

    @Test
    void publicApiNeedsNoSignInAndSetsNoCookies() {
        Response r = get("/api/destinations");

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.headers().getOrDefault("set-cookie", List.of())).isEmpty();
        assertThat(get("/actuator/health").status()).isEqualTo(200);
        assertThat(get("/").status()).isEqualTo(302);
    }

    @Test
    void websiteMaySendTheAuthorizationHeaderCrossOrigin() {
        Response allowed = options("/api/admin/me", "Origin", TestConstants.SITE_ORIGIN,
                "Access-Control-Request-Method", "GET", "Access-Control-Request-Headers", "authorization");
        Response other = options("/api/admin/me", "Origin", TestConstants.OTHER_ORIGIN,
                "Access-Control-Request-Method", "GET");

        assertThat(allowed.status()).isEqualTo(200);
        assertThat(allowed.headers().get("access-control-allow-origin")).containsExactly(TestConstants.SITE_ORIGIN);
        assertThat(String.join(",", allowed.headers().get("access-control-allow-headers")).toLowerCase())
                .contains("authorization");
        assertThat(other.status()).isEqualTo(403);
    }
}
