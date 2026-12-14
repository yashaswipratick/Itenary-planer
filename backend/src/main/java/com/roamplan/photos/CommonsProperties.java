package com.roamplan.photos;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Wikimedia Commons lookup settings (prefix {@code roamplan.commons}). Nothing has a built-in value; if any is
 * missing, adding photos is disabled (existing photos can still be reordered and removed).
 *
 * @param apiUrl          the Commons action API endpoint ({@code ROAMPLAN_COMMONS_API_URL})
 * @param userAgent       sent with every request, as Wikimedia's policy asks: the app's name and a contact URL
 *                        ({@code ROAMPLAN_COMMONS_USER_AGENT})
 * @param allowedLicences accepted licences, matched case-insensitively as prefixes of the file's short licence
 *                        name, e.g. "CC BY-SA" accepts "CC BY-SA 4.0" ({@code ROAMPLAN_COMMONS_LICENCES})
 * @param wikipediaApiUrl optional: the Wikipedia action API, used by "Find photos" to read a place's article
 *                        ({@code ROAMPLAN_WIKIPEDIA_API_URL}); without it, suggestions come from Commons search only
 */
@ConfigurationProperties("roamplan.commons")
public record CommonsProperties(String apiUrl, String userAgent, List<String> allowedLicences,
                                String wikipediaApiUrl) {

    public CommonsProperties {
        apiUrl = apiUrl == null ? "" : apiUrl.trim();
        userAgent = userAgent == null ? "" : userAgent.trim();
        wikipediaApiUrl = wikipediaApiUrl == null ? "" : wikipediaApiUrl.trim();
        allowedLicences = allowedLicences == null ? List.of()
                : allowedLicences.stream().filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public List<String> missingSettings() {
        List<String> missing = new ArrayList<>();
        if (apiUrl.isEmpty()) {
            missing.add("roamplan.commons.api-url");
        }
        if (userAgent.isEmpty()) {
            missing.add("roamplan.commons.user-agent");
        }
        if (allowedLicences.isEmpty()) {
            missing.add("roamplan.commons.allowed-licences");
        }
        return missing;
    }

    public boolean enabled() {
        return missingSettings().isEmpty();
    }
}
