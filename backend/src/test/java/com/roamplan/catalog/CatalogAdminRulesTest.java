package com.roamplan.catalog;

import static com.roamplan.TestConstants.SOURCE_URL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;

import com.roamplan.TestConstants;
import com.roamplan.common.ConflictException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CatalogAdminRulesTest {

    private static final Instant STORED = Instant.parse("2026-12-14T10:00:00.123Z");

    @Test
    void textIsTrimmedAndBlankBecomesNull() {
        assertThat(CatalogAdminService.text("  Coorg ")).isEqualTo("Coorg");
        assertThat(CatalogAdminService.text("   ")).isNull();
        assertThat(CatalogAdminService.text(null)).isNull();
    }

    @Test
    void urlsMustBeAbsoluteHttp() {
        assertThat(CatalogAdminService.url(" " + SOURCE_URL + " ", "f")).isEqualTo(SOURCE_URL);
        assertThat(CatalogAdminService.url("", "f")).isNull();
        for (String bad : TestConstants.INVALID_SITE_URLS) {
            assertThatThrownBy(() -> CatalogAdminService.url(bad, "f")).as(bad)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void editsMustStartFromTheStoredVersion() {
        assertThatNoException().isThrownBy(() -> CatalogAdminService.checkNotStale(STORED, STORED, "place"));
        assertThatNoException().isThrownBy(() -> CatalogAdminService.checkNotStale(null, STORED, "place"));
        assertThatThrownBy(() -> CatalogAdminService.checkNotStale(STORED, STORED.minusMillis(1), "place"))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> CatalogAdminService.checkNotStale(STORED, null, "place"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void hiddenFlagControlsPublicVisibility() {
        assertThat(place(null).publiclyVisible()).isTrue();
        assertThat(place(false).publiclyVisible()).isTrue();
        assertThat(place(true).publiclyVisible()).isFalse();
    }

    private static Place place(Boolean hidden) {
        return new Place("p", "d", "P", null, "c", null, null, null, null, null, null, null, null, null, null, null,
                null, null, hidden, null, null);
    }
}
