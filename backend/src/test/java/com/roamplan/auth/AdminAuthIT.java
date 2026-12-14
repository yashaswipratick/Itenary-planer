package com.roamplan.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.roamplan.IntegrationTest;
import com.roamplan.TestGoogleTokens;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;

/** /api/admin/** accepts only valid Google ID tokens of allow-listed accounts; everything else stays public. */
class AdminAuthIT extends IntegrationTest {

    private static final String ADMIN = "admin@example.test"; // allow-listed as " Admin@Example.test "

    private Response me(String token) {
        return get("/api/admin/me", "Authorization", "Bearer " + token);
    }

    @Test
    void adminSeesTheirOwnProfile() {
        Response r = me(TestGoogleTokens.token("ADMIN@example.TEST"));

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("email").asString()).isEqualTo("ADMIN@example.TEST");
        assertThat(r.body().get("name").asString()).isEqualTo("Test Person");
    }

    @Test
    void secondAllowListedAccountIsAlsoAdmin() {
        assertThat(me(TestGoogleTokens.token("second-admin@example.test")).status()).isEqualTo(200);
    }

    @Test
    void signedInButNotAllowListedIsForbidden() {
        assertThat(me(TestGoogleTokens.token("someone@example.test")).status()).isEqualTo(403);
    }

    @Test
    void missingOrMalformedTokenIsUnauthorized() {
        Response none = get("/api/admin/me");

        assertThat(none.status()).isEqualTo(401);
        assertThat(none.headers().get("www-authenticate")).anyMatch(h -> h.startsWith("Bearer"));
        assertThat(me("not-a-jwt").status()).isEqualTo(401);
        assertThat(get("/api/admin/me", "Authorization", "Basic YWRtaW46YWRtaW4=").status()).isEqualTo(401);
    }

    @Test
    void invalidTokensAreRejectedEvenForAnAdminEmail() {
        assertThat(me(TestGoogleTokens.signedWithOtherKey(ADMIN)).status()).as("forged signature").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.audience("another-site"))).status())
                .as("issued for another site").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.issuer("https://evil.example.test"))).status())
                .as("not issued by Google").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.claim("email_verified", false))).status())
                .as("unverified email").isEqualTo(401);
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c
                .issueTime(Date.from(Instant.now().minusSeconds(7200)))
                .expirationTime(Date.from(Instant.now().minusSeconds(3600))))).status())
                .as("expired").isEqualTo(401);
    }

    @Test
    void googleAlsoIssuesTokensWithTheShortIssuer() {
        assertThat(me(TestGoogleTokens.token(ADMIN, c -> c.issuer("accounts.google.com"))).status()).isEqualTo(200);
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
        Response allowed = options("/api/admin/me", "Origin", "https://site.example.test",
                "Access-Control-Request-Method", "GET", "Access-Control-Request-Headers", "authorization");
        Response other = options("/api/admin/me", "Origin", "https://evil.example.test",
                "Access-Control-Request-Method", "GET");

        assertThat(allowed.status()).isEqualTo(200);
        assertThat(allowed.headers().get("access-control-allow-origin")).containsExactly("https://site.example.test");
        assertThat(String.join(",", allowed.headers().get("access-control-allow-headers")).toLowerCase())
                .contains("authorization");
        assertThat(other.status()).isEqualTo(403);
    }
}
