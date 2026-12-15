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

    // ---------------------------------------------------------------- Wikimedia Commons (served by StubCommons)

    public static final String COMMONS_USER_AGENT = "RoamPlan-IT/0 (https://site.example.test/contact)";
    public static final String COMMONS_LICENCES_SETTING = "CC0, CC BY, Public domain";
    public static final List<String> COMMONS_LICENCES = List.of("CC0", "CC BY", "Public domain");
    public static final String COMMONS_FILE_PAGES = "https://commons.example.test/wiki/";
    public static final String COMMONS_IMAGES = "https://images.example.test/thumb/";
    /** Files the stub knows. The names say what each one tests. */
    public static final String FREE_PHOTO = "File:It free photo.jpg";
    public static final String SECOND_FREE_PHOTO = "File:It second photo.png";
    public static final String NON_FREE_PHOTO = "File:It non free.jpg";
    public static final String TINY_PHOTO = "File:It tiny.jpg";
    public static final String DRAWING = "File:It drawing.svg";
    public static final String FAILING_FILE = "File:It commons down.jpg";
    public static final String MISSING_FILE = "File:It does not exist.jpg";
    public static final String PHOTO_AUTHOR = "Test Photographer";
    public static final String PHOTO_DESCRIPTION = "A waterfall in the test hills";
    public static final String FREE_LICENCE = "CC BY-SA 4.0";
    public static final String NON_FREE_LICENCE = "Fair use";

    // ---------------------------------------------------------------- "Find photos" (served by StubCommons)

    /** A place name the stub's Wikipedia and Commons search know about. */
    public static final String FINDABLE_PLACE_NAME = "Zorbo Falls";
    public static final String FINDABLE_ARTICLE = "Zorbo Falls";
    public static final String LEAD_PHOTO = "File:Zorbo lead.jpg";
    public static final String ARTICLE_PHOTO = "File:Zorbo article photo.jpg";
    public static final String ARTICLE_LOGO = "File:Zorbo logo.svg";
    public static final String ARTICLE_MAP = "File:Zorbo district map.png";
    public static final String SEARCH_PHOTO = "File:Zorbo falls from above.jpg";
    public static final String SEARCH_NON_FREE = "File:Zorbo falls nonfree.jpg";
    public static final String SEARCH_UNRELATED = "File:Unrelated waterfall.jpg";

    /** Stands in for the commit and branch Render sets on a deploy (RENDER_GIT_COMMIT, RENDER_GIT_BRANCH). */
    public static final String DEPLOY_COMMIT = "0123456789abcdef0123456789abcdef01234567";
    public static final String DEPLOY_BRANCH = "test-branch";
}
