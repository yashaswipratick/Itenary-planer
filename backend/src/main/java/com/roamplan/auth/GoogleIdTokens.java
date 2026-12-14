package com.roamplan.auth;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;

/**
 * Rules a Google ID token must pass on top of its signature. The accepted issuers and our client id come from
 * configuration ({@link AuthProperties}); nothing provider-specific is built in.
 */
public final class GoogleIdTokens {

    private GoogleIdTokens() {
    }

    /** Expiry/not-before (60 s skew), issuer in {@code issuers}, audience = our client id, verified email. */
    public static OAuth2TokenValidator<Jwt> validator(String clientId, Set<String> issuers) {
        return new DelegatingOAuth2TokenValidator<>(List.of(
                new JwtTimestampValidator(),
                // read as a string: an issuer such as "accounts.example" is not a URL, so Jwt#getIssuer() would throw
                require(jwt -> issuers.contains(jwt.getClaimAsString("iss")), "issuer is not accepted"),
                require(jwt -> !clientId.isBlank() && jwt.getAudience() != null && jwt.getAudience().contains(clientId),
                        "token was not issued for this site"),
                require(jwt -> jwt.getClaimAsString("email") != null
                                && Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
                        "email address is not verified")));
    }

    private static OAuth2TokenValidator<Jwt> require(Predicate<Jwt> rule, String description) {
        OAuth2Error error = new OAuth2Error("invalid_token", description, null);
        return jwt -> rule.test(jwt) ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(error);
    }
}
