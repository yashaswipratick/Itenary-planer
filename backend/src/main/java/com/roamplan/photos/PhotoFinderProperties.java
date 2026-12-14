package com.roamplan.photos;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tuning of "Find photos" (prefix {@code roamplan.photos.finder}); defaults are in application.yml and each value can
 * be overridden by an environment variable (picked up on restart). Invalid values stop the application at startup.
 *
 * @param maxSuggestions most photos shown ({@code ROAMPLAN_PHOTO_FINDER_MAX_SUGGESTIONS})
 * @param maxCandidates  most files checked on Commons per search ({@code ROAMPLAN_PHOTO_FINDER_MAX_CANDIDATES})
 * @param searchLimit    Commons search results read per query ({@code ROAMPLAN_PHOTO_FINDER_SEARCH_LIMIT})
 * @param skipFiles      regular expression (case-insensitive) for file names that are rarely photos of the place,
 *                       such as maps and logos ({@code ROAMPLAN_PHOTO_FINDER_SKIP_FILES})
 * @param genericWords   words too common in place names to show that a file is about the place
 *                       ({@code ROAMPLAN_PHOTO_FINDER_GENERIC_WORDS}, comma-separated)
 */
@ConfigurationProperties("roamplan.photos.finder")
public record PhotoFinderProperties(int maxSuggestions, int maxCandidates, int searchLimit, String skipFiles,
                                    List<String> genericWords) {

    public PhotoFinderProperties {
        require(maxSuggestions, 1, 50, "max-suggestions");
        require(maxCandidates, 1, 200, "max-candidates");
        require(searchLimit, 1, 500, "search-limit");
        skipFiles = skipFiles == null ? "" : skipFiles.strip();
        try {
            Pattern.compile(skipFiles);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("roamplan.photos.finder.skip-files is not a valid regular expression: "
                    + e.getDescription(), e);
        }
        genericWords = genericWords == null ? List.of() : genericWords.stream().filter(Objects::nonNull)
                .map(w -> w.strip().toLowerCase(Locale.ROOT)).filter(w -> !w.isEmpty()).distinct().toList();
    }

    /** The skip pattern, compiled; an empty setting skips nothing. */
    public Pattern skipPattern() {
        return skipFiles.isEmpty() ? null : Pattern.compile(skipFiles, Pattern.CASE_INSENSITIVE);
    }

    public Set<String> genericWordSet() {
        return genericWords.stream().collect(Collectors.toUnmodifiableSet());
    }

    private static void require(int value, int min, int max, String name) {
        if (value < min || value > max) {
            throw new IllegalArgumentException("roamplan.photos.finder." + name + " must be between " + min + " and "
                    + max + ", was " + value);
        }
    }
}
