package com.roamplan;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.roamplan.auth.GoogleIdTokens;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.function.UnaryOperator;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Stands in for the identity provider in tests (values from {@link TestConstants}): signs ID tokens with a key
 * generated per run, and gives the application a decoder that trusts that key while applying exactly the production
 * rules ({@link GoogleIdTokens#validator}).
 */
public final class TestGoogleTokens {

    public static final RSAKey KEY = generate();
    public static final RSAKey OTHER_KEY = generate();

    private TestGoogleTokens() {
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {
        @Bean
        @Primary
        JwtDecoder testGoogleIdTokenDecoder() throws JOSEException {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build();
            decoder.setJwtValidator(GoogleIdTokens.validator(TestConstants.CLIENT_ID, TestConstants.ISSUER_SET));
            return decoder;
        }
    }

    /** A valid ID token for this email; adjust claims to make it invalid. */
    public static String token(String email, UnaryOperator<JWTClaimsSet.Builder> adjust) {
        return sign(KEY, adjust.apply(claims(email)).build());
    }

    public static String token(String email) {
        return token(email, c -> c);
    }

    public static String signedWithOtherKey(String email) {
        return sign(OTHER_KEY, claims(email).build());
    }

    private static JWTClaimsSet.Builder claims(String email) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(TestConstants.ISSUER)
                .audience(TestConstants.CLIENT_ID)
                .subject(TestConstants.SUBJECT)
                .claim("email", email)
                .claim("email_verified", true)
                .claim("name", TestConstants.PERSON_NAME)
                .claim("picture", TestConstants.PICTURE_URL)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(Duration.ofHours(1))));
    }

    private static String sign(RSAKey key, JWTClaimsSet claims) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey generate() {
        try {
            return new RSAKeyGenerator(2048).keyID(java.util.UUID.randomUUID().toString()).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
