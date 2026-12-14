package com.roamplan.photos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The matching rules "Find photos" uses to keep search results about the right place. */
class PhotoFinderRulesTest {

    @Test
    void keepsTheDistinctiveWordsOfAName() {
        assertThat(PhotoFinder.tokens("Abbey Falls (Coorg)")).containsExactly("abbey", "coorg");
        assertThat(PhotoFinder.tokens("Talakaveri (Talacauvery)")).containsExactly("talakaveri", "talacauvery");
        assertThat(PhotoFinder.tokens("Iruppu Falls")).containsExactly("iruppu");
        // only generic words: keep them rather than match everything
        assertThat(PhotoFinder.tokens("National Park")).containsExactly("national", "park");
        assertThat(PhotoFinder.tokens("A B")).isEmpty();
    }

    @Test
    void titleMustMentionThePlace() {
        List<String> tokens = PhotoFinder.tokens("Abbey Falls");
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
            assertThat(PhotoFinder.NOT_A_PHOTO.matcher(title).find()).as(title).isTrue();
        }
        for (String title : List.of("File:Abbey Falls New.jpg", "File:Mapusa market.jpg")) {
            assertThat(PhotoFinder.NOT_A_PHOTO.matcher(title).find()).as(title).isFalse();
        }
    }
}
