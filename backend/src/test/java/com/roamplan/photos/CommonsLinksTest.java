package com.roamplan.photos;

import static com.roamplan.TestConstants.COMMONS_LICENCES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** Link parsing and metadata cleaning. Hosts are placeholders: parsing never depends on the host. */
class CommonsLinksTest {

    private static final String TITLE = "File:Abbey Falls (Coorg) 2.jpg";

    @ParameterizedTest
    @ValueSource(strings = {
            "https://files.example.test/wiki/File:Abbey_Falls_(Coorg)_2.jpg",
            "https://files.example.test/wiki/File:Abbey_Falls_%28Coorg%29_2.jpg?uselang=en",
            "https://m.files.example.test/wiki/File:Abbey_Falls_(Coorg)_2.jpg#Summary",
            "https://wiki.example.test/wiki/Abbey_Falls#/media/File:Abbey_Falls_(Coorg)_2.jpg",
            "https://files.example.test/w/index.php?title=File:Abbey_Falls_(Coorg)_2.jpg&oldid=1",
            "https://files.example.test/wiki/Special:FilePath/Abbey_Falls_(Coorg)_2.jpg",
            "https://images.example.test/wikipedia/commons/4/4f/Abbey_Falls_%28Coorg%29_2.jpg",
            "https://images.example.test/wikipedia/commons/thumb/4/4f/Abbey_Falls_(Coorg)_2.jpg/960px-Abbey_Falls_(Coorg)_2.jpg?utm_source=x",
            "File:Abbey Falls (Coorg) 2.jpg",
            "  Image:Abbey_Falls_(Coorg)_2.jpg ",
            "Abbey Falls (Coorg) 2.jpg",
            "abbey Falls (Coorg) 2.jpg"})
    void findsTheFileTitle(String link) {
        assertThat(CommonsLinks.fileTitle(link)).isEqualTo(TITLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "https://example.test/some/page", "https://wiki.example.test/wiki/Abbey_Falls",
            "File:", "File:no-extension", "javascript:alert(1)"})
    void rejectsLinksWithoutAFile(String link) {
        assertThatThrownBy(() -> CommonsLinks.fileTitle(link)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sameFileComparesTitles() {
        assertThat(CommonsLinks.sameFile("https://files.example.test/wiki/File:A_b.jpg", "File:A b.jpg")).isTrue();
        assertThat(CommonsLinks.sameFile("File:A b.jpg", "File:A c.jpg")).isFalse();
        assertThat(CommonsLinks.sameFile(null, "File:A b.jpg")).isFalse();
    }

    @Test
    void acceptsOnlyAllowedFreeLicences() {
        assertThat(CommonsLinks.licenceAccepted("CC BY-SA 4.0", null, COMMONS_LICENCES)).isTrue();
        assertThat(CommonsLinks.licenceAccepted("cc0", "", COMMONS_LICENCES)).isTrue();
        assertThat(CommonsLinks.licenceAccepted("Public domain", "false", COMMONS_LICENCES)).isTrue();
        assertThat(CommonsLinks.licenceAccepted("CC BY-SA 4.0", "true", COMMONS_LICENCES)).isFalse();
        assertThat(CommonsLinks.licenceAccepted("Fair use", null, COMMONS_LICENCES)).isFalse();
        assertThat(CommonsLinks.licenceAccepted("GFDL", null, COMMONS_LICENCES)).isFalse();
        assertThat(CommonsLinks.licenceAccepted("", null, COMMONS_LICENCES)).isFalse();
    }

    @Test
    void cleansMetadataHtml() {
        assertThat(CommonsLinks.plainText("<p>Falls &amp; <b>pool</b>\n here</p>", 200)).isEqualTo("Falls & pool here");
        assertThat(CommonsLinks.plainText("x".repeat(50), 10)).hasSize(10).endsWith("…");
        assertThat(CommonsLinks.credit("No machine-readable author provided. <a href=\"//x\">Nma</a> assumed "
                + "(based on copyright claims).")).isEqualTo("Nma");
        assertThat(CommonsLinks.credit("<span>Jane</span>")).isEqualTo("Jane");
        assertThat(CommonsLinks.credit("")).isEqualTo("Unknown author");
        assertThat(CommonsLinks.withoutQuery("https://i.example.test/a.jpg?utm=1#x")).isEqualTo("https://i.example.test/a.jpg");
    }
}
