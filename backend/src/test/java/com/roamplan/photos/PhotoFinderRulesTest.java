package com.roamplan.photos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import com.roamplan.RenderBlueprint;
import org.junit.jupiter.api.Test;

/** The matching rules "Find photos" uses, with the default tuning from application.yml. */
class PhotoFinderRulesTest {

    private static final PhotoFinderProperties DEFAULTS = defaults();
    private static final Set<String> GENERIC = DEFAULTS.genericWordSet();
    private static final Pattern SKIP = DEFAULTS.skipPattern();

    private static PhotoFinderProperties defaults() {
        return RenderBlueprint.bind("roamplan.photos.finder", PhotoFinderProperties.class, null);
    }

    @Test
    void defaultsAreSensible() {
        assertThat(DEFAULTS.maxSuggestions()).isPositive();
        assertThat(DEFAULTS.maxCandidates()).isGreaterThanOrEqualTo(DEFAULTS.maxSuggestions());
        assertThat(GENERIC).contains("falls", "temple", "india");
    }

    /**
     * render.yaml sets the same tuning on Render at every deploy. Its values must be valid (or the API would not
     * start in production) and match application.yml, so local runs and tests behave like production.
     */
    @Test
    void renderBlueprintSetsTheSameValidTuning() {
        Map<String, Object> env = RenderBlueprint.values("ROAMPLAN_PHOTO_FINDER_");
        assertThat(env).hasSize(5);
        assertThat(RenderBlueprint.bind("roamplan.photos.finder", PhotoFinderProperties.class, env))
                .isEqualTo(DEFAULTS);
    }

    @Test
    void invalidTuningStopsStartup() {
        assertThatThrownBy(() -> new PhotoFinderProperties(0, 40, 30, "", List.of()))
                .hasMessageContaining("max-suggestions");
        assertThatThrownBy(() -> new PhotoFinderProperties(12, 40, 30, "logo|(", List.of()))
                .hasMessageContaining("skip-files");
        assertThat(new PhotoFinderProperties(12, 40, 30, " ", List.of(" Falls ", "falls")).genericWords())
                .containsExactly("falls");
        assertThat(PhotoFinder.skipped("File:Logo.svg", new PhotoFinderProperties(12, 40, 30, "", List.of())
                .skipPattern())).as("empty pattern skips nothing").isFalse();
    }

    @Test
    void keepsTheDistinctiveWordsOfAName() {
        assertThat(PhotoFinder.tokens("Abbey Falls (Coorg)", GENERIC)).containsExactly("abbey", "coorg");
        assertThat(PhotoFinder.tokens("Talakaveri (Talacauvery)", GENERIC)).containsExactly("talakaveri", "talacauvery");
        assertThat(PhotoFinder.tokens("Iruppu Falls", GENERIC)).containsExactly("iruppu");
        // only generic words: keep them rather than match everything
        assertThat(PhotoFinder.tokens("National Park", GENERIC)).containsExactly("national", "park");
        assertThat(PhotoFinder.tokens("A B", GENERIC)).isEmpty();
    }

    @Test
    void titleMustMentionThePlace() {
        List<String> tokens = PhotoFinder.tokens("Abbey Falls", GENERIC);
        assertThat(PhotoFinder.mentions("File:Abbey falls 2010.jpg", tokens)).isTrue();
        assertThat(PhotoFinder.mentions("File:Abbey_Falls_Coorg.jpg", tokens)).isTrue();
        assertThat(PhotoFinder.mentions("File:Iruppu falls.jpg", tokens)).isFalse();
        assertThat(PhotoFinder.mentions("File:Westminster Abbeyfield.jpg", tokens)).as("whole words only").isFalse();
    }

    @Test
    void readsTheArticleTitleFromAWikipediaLink() {
        assertThat(PhotoFinder.articleTitle("https://wiki.example.test/wiki/Abbey_Falls")).isEqualTo("Abbey Falls");
        assertThat(PhotoFinder.articleTitle("https://wiki.example.test/wiki/Talakaveri_%28Talacauvery%29#History"))
                .isEqualTo("Talakaveri (Talacauvery)");
        assertThat(PhotoFinder.articleTitle("https://wiki.example.test/wiki/File:X.jpg")).isNull();
        assertThat(PhotoFinder.articleTitle("https://tourism.example.test/abbey-falls")).isNull();
        assertThat(PhotoFinder.articleTitle(null)).isNull();
    }

    @Test
    void skipsFilesThatAreRarelyPhotosOfThePlace() {
        for (String title : List.of("File:Commons-logo.svg", "File:Kodagu district map.png", "File:India location map.jpg",
                "File:Flag of Karnataka.jpg", "File:Abbi falls.webm", "File:Karnataka small.jpg")) {
            assertThat(PhotoFinder.skipped(title, SKIP)).as(title).isTrue();
        }
        for (String title : List.of("File:Abbey Falls New.jpg", "File:Mapusa market.jpg")) {
            assertThat(PhotoFinder.skipped(title, SKIP)).as(title).isFalse();
        }
    }
}
