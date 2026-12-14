package com.roamplan.auth;

import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;

/**
 * Rules a Google ID token must pass, on top of its signature (checked against Google's published keys).
 * See https://developers.google.com/identity/gsi/web/guides/verify-google-id-token
 */
public final class GoogleIdTokens {

    /** Google issues ID tokens with either form of its issuer. */
    static final Set<String> ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");

    private GoogleIdTokens() {
    }

    /** Expiry/not-before (60 s skew), issuer, audience = our client id, and a verified email address. */
    public static OAuth2TokenValidator<Jwt> validator(String clientId) {
        return new DelegatingOAuth2TokenValidator<>(List.of(
                new JwtTimestampValidator(),
                // read as a string: "accounts.google.com" is not a URL, so Jwt#getIssuer() would throw
                require(jwt -> ISSUERS.contains(jwt.getClaimAsString("iss")),
                        "issuer is not Google"),
                require(jwt -> !clientId.isBlank() && jwt.getAudience() != null && jwt.getAudience().contains(clientId),
                        "token was not issued for this site"),
                require(jwt -> jwt.getClaimAsString("email") != null
                                && Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
                        "email address is not verified")));
    }

    private static OAuth2TokenValidator<Jwt> require(java.util.function.Predicate<Jwt> rule, String description) {
        OAuth2Error error = new OAuth2Error("invalid_token", description, null);
        return jwt -> rule.test(jwt) ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(error);
    }
}
