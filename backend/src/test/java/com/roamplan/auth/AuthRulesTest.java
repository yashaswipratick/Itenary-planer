package com.roamplan.auth;

import static com.roamplan.TestConstants.ADMIN_EMAIL;
import static com.roamplan.TestConstants.CLIENT_ID;
import static com.roamplan.TestConstants.DUMMY_TOKEN_VALUE;
import static com.roamplan.TestConstants.ISSUER;
import static com.roamplan.TestConstants.ISSUERS;
import static com.roamplan.TestConstants.ISSUER_SET;
import static com.roamplan.TestConstants.JWK_SET_URI;
import static com.roamplan.TestConstants.JWS_ALGORITHM;
import static com.roamplan.TestConstants.NON_ADMIN_EMAIL;
import static com.roamplan.TestConstants.OTHER_CLIENT_ID;
import static com.roamplan.TestConstants.SECOND_ADMIN_EMAIL;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class AuthRulesTest {

    private static Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder b = Jwt.withTokenValue(DUMMY_TOKEN_VALUE).header("alg", JWS_ALGORITHM)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600));
        claims.forEach(b::claim);
        return b.build();
    }

    private static Map<String, Object> validClaims(String audience) {
        return Map.of("iss", ISSUER, "aud", List.of(audience), "email", ADMIN_EMAIL, "email_verified", true);
    }

    private static AuthProperties configured(List<String> emails) {
        return new AuthProperties(CLIENT_ID, emails, JWK_SET_URI, ISSUERS);
    }

    @Test
    void allowListIsTrimmedLowerCasedAndIgnoresBlanks() {
        AuthProperties p = new AuthProperties(" " + CLIENT_ID + " ",
                List.of(" " + ADMIN_EMAIL.toUpperCase(Locale.ROOT) + " ", "", SECOND_ADMIN_EMAIL),
                " " + JWK_SET_URI + " ", List.of(" " + ISSUER + " ", ""));

        assertThat(p.adminEmailSet()).containsExactlyInAnyOrder(ADMIN_EMAIL, SECOND_ADMIN_EMAIL);
        assertThat(p.googleClientId()).isEqualTo(CLIENT_ID);
        assertThat(p.googleJwkSetUri()).isEqualTo(JWK_SET_URI);
        assertThat(p.issuerSet()).containsExactly(ISSUER);
        assertThat(p.adminEnabled()).isTrue();
    }

    @Test
    void adminIsDisabledAndNamesWhatIsMissingWhenAnySettingIsAbsent() {
        assertThat(new AuthProperties(null, null, null, null).missingSettings()).containsExactly(
                "roamplan.auth.google-client-id", "roamplan.auth.admin-emails",
                "roamplan.auth.google-jwk-set-uri", "roamplan.auth.google-issuers");
        assertThat(new AuthProperties(CLIENT_ID, List.of(ADMIN_EMAIL), "", ISSUERS).adminEnabled()).isFalse();
        assertThat(new AuthProperties(CLIENT_ID, List.of(ADMIN_EMAIL), JWK_SET_URI, List.of(" ")).adminEnabled())
                .isFalse();
        assertThat(configured(List.of(" ")).adminEnabled()).isFalse();
        assertThat(configured(List.of(ADMIN_EMAIL)).missingSettings()).isEmpty();
    }

    @Test
    void emailMatchIsCaseInsensitive() {
        Set<String> admins = Set.of(ADMIN_EMAIL);

        assertThat(SecurityConfig.isAdmin(jwt(Map.of("email", ADMIN_EMAIL.toUpperCase(Locale.ROOT))), admins)).isTrue();
        assertThat(SecurityConfig.isAdmin(jwt(Map.of("email", NON_ADMIN_EMAIL)), admins)).isFalse();
        assertThat(SecurityConfig.isAdmin(jwt(Map.of("sub", "no-email")), admins)).isFalse();
    }

    @Test
    void validatorRequiresOurAudienceAndRejectsEverythingWhenClientIdIsBlank() {
        assertThat(GoogleIdTokens.validator(CLIENT_ID, ISSUER_SET).validate(jwt(validClaims(CLIENT_ID))).hasErrors())
                .isFalse();
        assertThat(GoogleIdTokens.validator(CLIENT_ID, ISSUER_SET).validate(jwt(validClaims(OTHER_CLIENT_ID)))
                .hasErrors()).isTrue();
        assertThat(GoogleIdTokens.validator("", ISSUER_SET).validate(jwt(validClaims(""))).hasErrors()).isTrue();
    }

    @Test
    void validatorRejectsEveryIssuerWhenNoneIsConfigured() {
        assertThat(GoogleIdTokens.validator(CLIENT_ID, Set.of()).validate(jwt(validClaims(CLIENT_ID))).hasErrors())
                .isTrue();
    }
}
