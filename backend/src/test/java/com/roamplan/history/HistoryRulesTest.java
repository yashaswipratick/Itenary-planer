package com.roamplan.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roamplan.RenderBlueprint;
import com.roamplan.catalog.Destination;
import com.roamplan.catalog.Photo;
import com.roamplan.catalog.Place;
import com.roamplan.history.Changes.FieldChange;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What counts as a change, how it is shown, and the retention setting. */
class HistoryRulesTest {

    private static final Instant T1 = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-01-02T10:00:00Z");
    private static final Photo A = new Photo("https://i.example.test/a.jpg", "Falls", "Ann", "CC0",
            "https://files.example.test/wiki/File:A.jpg");
    private static final Photo B = new Photo("https://i.example.test/b.jpg", "Pool", "Bob", "CC BY 4.0",
            "https://files.example.test/wiki/File:B.jpg");

    private static Place place(String name, String circuit, List<Photo> photos, Boolean hidden, Instant at, String by) {
        return new Place("p", "d", name, null, circuit, List.of("Nature"), null, null, "Overview", null, null, null,
                null, null, name, null, List.of(), photos, hidden, at, by);
    }

    @Test
    void aNewEntryListsEveryFilledField() {
        List<FieldChange> c = Changes.diff(Map.of(), Changes.snapshot(place("Falls", "North", List.of(A), null, T1, "x")));
        assertThat(c).extracting(FieldChange::field)
                .containsExactly("name", "destination", "circuit", "tags", "overview", "mapQuery", "photos", "visibility");
        assertThat(c).allMatch(f -> f.before() == null);
        assertThat(c).filteredOn(f -> f.field().equals("visibility")).extracting(FieldChange::after)
                .containsExactly("Visible");
    }

    @Test
    void anEditListsOnlyWhatChangedNotWhoOrWhen() {
        Place before = place("Falls", "North", List.of(A, B), null, T1, "a@example.test");
        Place after = place("Falls", "South", List.of(B, A), true, T2, "b@example.test");
        List<FieldChange> c = Changes.diff(Changes.snapshot(before), Changes.snapshot(after));
        assertThat(c).extracting(FieldChange::field).containsExactly("circuit", "photos", "visibility");
        FieldChange photos = c.get(1);
        assertThat(photos.before()).startsWith("Falls — Ann · CC0 (File:A.jpg)");
        assertThat(photos.after()).startsWith("Pool — Bob · CC BY 4.0 (File:B.jpg)");
        assertThat(c.get(2)).isEqualTo(new FieldChange("visibility", "Visible", "Hidden"));
    }

    @Test
    void savingWithoutChangesIsNotAChange() {
        Place p = place("Falls", "North", List.of(A), null, T1, "a");
        assertThat(Changes.diff(Changes.snapshot(p), Changes.snapshot(place("Falls", "North", List.of(A), false, T2, "b"))))
                .as("hidden null and false both mean visible").isEmpty();
    }

    @Test
    void clearedFieldsAndLongTextAreReadable() {
        Destination before = new Destination("d", "Coorg", "India", "Karnataka", "Kodagu", "Hills", "x".repeat(5000), null,
                null, A, T1, "a");
        Destination after = new Destination("d", "Coorg", "India", "  ", "Kodagu", "Hills", "y", null, null, null, T2, "a");
        List<FieldChange> c = Changes.diff(Changes.snapshot(before), Changes.snapshot(after));
        assertThat(c).extracting(FieldChange::field).containsExactly("state", "summary", "heroPhoto");
        assertThat(c.get(0)).isEqualTo(new FieldChange("state", "Karnataka", null));
        assertThat(c.get(1).before()).hasSize(Changes.MAX_VALUE).endsWith("…");
        assertThat(c.get(2).after()).isNull();
    }

    @Test
    void retentionSetting() {
        assertThat(new HistoryProperties(365).ttlSeconds()).isEqualTo(365 * 86_400);
        assertThat(new HistoryProperties(0).ttlSeconds()).as("0 = no expiry").isZero();
        assertThat(new HistoryProperties(365).monthsToScan()).isGreaterThanOrEqualTo(13);
        assertThat(new HistoryProperties(0).monthsToScan()).isEqualTo(HistoryProperties.MONTHS_WHEN_KEPT_FOREVER);
        assertThatThrownBy(() -> new HistoryProperties(-1)).hasMessageContaining("retention-days");
    }

    @Test
    void renderBlueprintKeepsTheDefaultRetention() {
        Map<String, Object> env = RenderBlueprint.values("ROAMPLAN_HISTORY_");
        assertThat(env).containsOnlyKeys("ROAMPLAN_HISTORY_RETENTION_DAYS");
        assertThat(RenderBlueprint.bind("roamplan.history", HistoryProperties.class, env))
                .isEqualTo(RenderBlueprint.bind("roamplan.history", HistoryProperties.class, null));
    }
}
