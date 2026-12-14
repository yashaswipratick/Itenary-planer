package com.roamplan;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

/**
 * Dummy values shared by tests. All hosts are under the reserved example.test domain: tests never use real
 * identity-provider URLs, client ids or accounts.
 */
public final class TestConstants {

    private TestConstants() {
    }

    // --- sign-in (stand-in identity provider) ---
    public static final String CLIENT_ID = "it-client.example.test";
    public static final String OTHER_CLIENT_ID = "another-site.example.test";
    /** Accepted issuers: one URL form and one bare-host form (the bare form is not a valid URL). */
    public static final String ISSUER = "https://issuer.example.test";
    public static final String SHORT_ISSUER = "issuer.example.test";
    public static final List<String> ISSUERS = List.of(ISSUER, SHORT_ISSUER);
    public static final Set<String> ISSUER_SET = Set.copyOf(ISSUERS);
    public static final String OTHER_ISSUER = "https://evil.example.test";
    /** Never fetched in tests: the integration tests replace the decoder with one trusting a local key. */
    public static final String JWK_SET_URI = "https://keys.example.test/certs";
    public static final String JWS_ALGORITHM = SignatureAlgorithm.RS256.getName();
    public static final String DUMMY_TOKEN_VALUE = "dummy-token";
    public static final String SUBJECT = "1234567890";
    public static final String PERSON_NAME = "Test Person";
    public static final String PICTURE_URL = "https://pictures.example.test/p.png";

    // --- accounts ---
    public static final String ADMIN_EMAIL = "admin@example.test";
    public static final String SECOND_ADMIN_EMAIL = "second-admin@example.test";
    public static final String NON_ADMIN_EMAIL = "someone@example.test";
    /** The allow-list as configured: mixed case and spaces, to prove normalisation. */
    public static final String ADMIN_EMAILS_SETTING = " Admin@Example.test , " + SECOND_ADMIN_EMAIL;

    // --- a non-bearer credential, to prove other schemes are refused ---
    public static final String DUMMY_BASIC_USER = "dummy-user";
    public static final String DUMMY_BASIC_PASSWORD = "dummy-password";

    public static String basicAuthorizationHeader() {
        String pair = DUMMY_BASIC_USER + ":" + DUMMY_BASIC_PASSWORD;
        return "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
    }

    // --- catalogue editing (ids created by tests are removed again) ---
    public static final String TEST_ID_PREFIX = "it-";
    /** A seeded place the admin tests edit and then restore. */
    public static final String SEEDED_PLACE_ID = "abbey-falls";
    public static final String SEEDED_DESTINATION_ID = "coorg";
    public static final String OTHER_SEEDED_DESTINATION_ID = "kerala-border";
    public static final String SOURCE_URL = "https://source.example.test/article";

    // --- website ---
    public static final String SITE_URL = "https://site.example.test/app/";
    public static final String SITE_ORIGIN = "https://site.example.test";
    public static final String OTHER_ORIGIN = "https://evil.example.test";
    /** Values that must be refused as the site URL: relative, script, non-HTTP scheme, no host. */
    public static final List<String> INVALID_SITE_URLS = List.of(
            "/app/", "javascript:alert(1)", "ftp://files.example.test/", "https://");
}
