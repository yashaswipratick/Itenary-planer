package com.roamplan.auth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Admin sign-in settings (prefix {@code roamplan.auth}). Nothing has a built-in value: every setting comes from
 * configuration (env vars on Render, VM options locally). If any is missing, admin sign-in is disabled.
 *
 * @param googleClientId  the website's Google OAuth client id ({@code ROAMPLAN_GOOGLE_CLIENT_ID})
 * @param adminEmails     accounts allowed into /api/admin/**, case-insensitive ({@code ROAMPLAN_ADMIN_EMAILS})
 * @param googleJwkSetUri where the keys that sign ID tokens are published ({@code ROAMPLAN_GOOGLE_JWK_SET_URI})
 * @param googleIssuers   accepted values of the token's "iss" claim ({@code ROAMPLAN_GOOGLE_ISSUERS})
 */
@ConfigurationProperties("roamplan.auth")
public record AuthProperties(String googleClientId, List<String> adminEmails, String googleJwkSetUri,
                             List<String> googleIssuers) {

    public AuthProperties {
        googleClientId = trim(googleClientId);
        googleJwkSetUri = trim(googleJwkSetUri);
        adminEmails = adminEmails == null ? List.of() : adminEmails;
        googleIssuers = googleIssuers == null ? List.of() : googleIssuers;
    }

    /** Normalised allow-list: trimmed, lower-case, blanks dropped. */
    public Set<String> adminEmailSet() {
        return clean(adminEmails).stream().map(e -> e.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Accepted issuers, trimmed, blanks dropped. */
    public Set<String> issuerSet() {
        return Set.copyOf(clean(googleIssuers));
    }

    /** Names of the settings that are not configured; empty when admin sign-in is enabled. */
    public List<String> missingSettings() {
        List<String> missing = new ArrayList<>();
        if (googleClientId.isEmpty()) {
            missing.add("roamplan.auth.google-client-id");
        }
        if (adminEmailSet().isEmpty()) {
            missing.add("roamplan.auth.admin-emails");
        }
        if (googleJwkSetUri.isEmpty()) {
            missing.add("roamplan.auth.google-jwk-set-uri");
        }
        if (issuerSet().isEmpty()) {
            missing.add("roamplan.auth.google-issuers");
        }
        return missing;
    }

    public boolean adminEnabled() {
        return missingSettings().isEmpty();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static List<String> clean(List<String> values) {
        return values.stream().filter(Objects::nonNull).map(String::trim).filter(v -> !v.isEmpty()).toList();
    }
}
