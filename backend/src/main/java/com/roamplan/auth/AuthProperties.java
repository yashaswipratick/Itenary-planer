package com.roamplan.auth;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Sign-in settings (prefix {@code roamplan.auth}).
 *
 * @param googleClientId the Google OAuth client id of the website. Public, not a secret. Blank = admin disabled.
 * @param adminEmails    Google accounts allowed to use /api/admin/**, compared case-insensitively
 * @param googleJwkSetUri where Google publishes the keys that sign its ID tokens
 */
@ConfigurationProperties("roamplan.auth")
public record AuthProperties(String googleClientId, List<String> adminEmails, String googleJwkSetUri) {

    public AuthProperties {
        googleClientId = googleClientId == null ? "" : googleClientId.trim();
        adminEmails = adminEmails == null ? List.of() : adminEmails;
        googleJwkSetUri = googleJwkSetUri == null || googleJwkSetUri.isBlank()
                ? "https://www.googleapis.com/oauth2/v3/certs" : googleJwkSetUri.trim();
    }

    /** Normalised allow-list: trimmed, lower-case, blanks dropped. */
    public Set<String> adminEmailSet() {
        return adminEmails.stream().filter(Objects::nonNull).map(e -> e.trim().toLowerCase(Locale.ROOT))
                .filter(e -> !e.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    public boolean adminEnabled() {
        return !googleClientId.isEmpty() && !adminEmailSet().isEmpty();
    }
}
