package com.roamplan.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class AuthRulesTest {

    private static Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder b = Jwt.withTokenValue("t").header("alg", "RS256")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600));
        claims.forEach(b::claim);
        return b.build();
    }

    private static Map<String, Object> google(String aud) {
        return Map.of("iss", "https://accounts.google.com", "aud", List.of(aud), "email", "a@b.test",
                "email_verified", true);
    }

    @Test
    void allowListIsTrimmedLowerCasedAndIgnoresBlanks() {
        AuthProperties p = new AuthProperties(" id ", List.of(" A@B.test ", "", "c@d.test"), null);

        assertThat(p.adminEmailSet()).containsExactlyInAnyOrder("a@b.test", "c@d.test");
        assertThat(p.googleClientId()).isEqualTo("id");
        assertThat(p.googleJwkSetUri()).isEqualTo("https://www.googleapis.com/oauth2/v3/certs");
        assertThat(p.adminEnabled()).isTrue();
    }

    @Test
    void adminIsDisabledWithoutClientIdOrEmails() {
        assertThat(new AuthProperties("", List.of("a@b.test"), null).adminEnabled()).isFalse();
        assertThat(new AuthProperties("id", List.of(" "), null).adminEnabled()).isFalse();
        assertThat(new AuthProperties(null, null, null).adminEnabled()).isFalse();
    }

    @Test
    void emailMatchIsCaseInsensitive() {
        Set<String> admins = Set.of("a@b.test");

        assertThat(SecurityConfig.isAdmin(jwt(Map.of("email", "A@B.TEST")), admins)).isTrue();
        assertThat(SecurityConfig.isAdmin(jwt(Map.of("email", "x@b.test")), admins)).isFalse();
        assertThat(SecurityConfig.isAdmin(jwt(Map.of("sub", "1")), admins)).isFalse();
    }

    @Test
    void validatorRequiresOurAudienceAndRejectsEverythingWhenClientIdIsBlank() {
        assertThat(GoogleIdTokens.validator("ours").validate(jwt(google("ours"))).hasErrors()).isFalse();
        assertThat(GoogleIdTokens.validator("ours").validate(jwt(google("theirs"))).hasErrors()).isTrue();
        assertThat(GoogleIdTokens.validator("").validate(jwt(google(""))).hasErrors()).isTrue();
    }
}
