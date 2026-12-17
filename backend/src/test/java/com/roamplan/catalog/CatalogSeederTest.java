package com.roamplan.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CatalogSeederTest {

    private static final Instant NOW = Instant.parse("2026-12-14T09:00:00Z");
    private static final Instant EARLIER = Instant.parse("2026-01-01T00:00:00Z");

    private final DestinationRepository destinations = mock(DestinationRepository.class);
    private final PlaceRepository places = mock(PlaceRepository.class);
    private final PlaceSummaryRepository summaries = mock(PlaceSummaryRepository.class);
    private final SeedStateStore state = mock(SeedStateStore.class);

    @BeforeEach
    void emptyDatabase() {
        when(destinations.findById(anyString())).thenReturn(Optional.empty());
        when(places.findById(anyString())).thenReturn(Optional.empty());
        when(summaries.findByDestinationId(anyString())).thenReturn(List.of());
        when(state.appliedVersion(anyString())).thenReturn(Optional.empty());
    }

    private CatalogSeeder seeder(SeedMode mode) {
        return new CatalogSeeder(destinations, places, summaries, state, mode, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Destination destination(String updatedBy) {
        return new Destination("coorg", "Coorg", "India", "Karnataka", "Kodagu", "t", "s", "Oct–Mar", null, null,
                updatedBy == null ? null : EARLIER, updatedBy);
    }

    private static Place place(String id, String destination, String circuit, String name, String updatedBy) {
        return new Place(id, destination, name, "area", circuit, List.of(), null, "1 hour", "overview", null, null,
                null, null, null, name, null, List.of(), List.of(), null, updatedBy == null ? null : EARLIER, updatedBy);
    }

    private static CatalogSeeder.Catalog catalog(Place... ps) {
        return new CatalogSeeder.Catalog(List.of(destination(null)), List.of(ps));
    }

    @Test
    void freshDatabaseIsSeededAndStampedAsSeed() {
        CatalogSeeder.Result r = seeder(SeedMode.SYNC).apply(catalog(place("a", "coorg", "c1", "A", null)), "v1");

        assertThat(r).isEqualTo(new CatalogSeeder.Result(true, 2, 0));
        ArgumentCaptor<Place> saved = ArgumentCaptor.forClass(Place.class);
        verify(places).save(saved.capture());
        assertThat(saved.getValue().updatedBy()).isEqualTo("seed");
        assertThat(saved.getValue().updatedAt()).isEqualTo(NOW);
        verify(summaries).save(any(PlaceSummary.class));
        verify(state).markApplied("catalog", "v1", NOW);
    }

    @Test
    void unchangedSeedFileIsNotReapplied() {
        when(state.appliedVersion("catalog")).thenReturn(Optional.of("v1"));

        assertThat(seeder(SeedMode.SYNC).apply(catalog(place("a", "coorg", "c1", "A", null)), "v1").applied()).isFalse();
        verify(places, never()).save(any());
        verify(destinations, never()).save(any());
        verify(state, never()).markApplied(anyString(), anyString(), any());
    }

    @Test
    void changedSeedFileUpdatesSeededRowsButKeepsEditedOnes() {
        when(state.appliedVersion("catalog")).thenReturn(Optional.of("v1"));
        when(destinations.findById("coorg")).thenReturn(Optional.of(destination("admin@example.com")));
        when(places.findById("seeded")).thenReturn(Optional.of(place("seeded", "coorg", "c1", "Old", "seed")));
        when(places.findById("legacy")).thenReturn(Optional.of(place("legacy", "coorg", "c1", "Legacy", null)));
        when(places.findById("edited")).thenReturn(Optional.of(place("edited", "coorg", "c1", "Mine", "admin@example.com")));

        CatalogSeeder.Result r = seeder(SeedMode.SYNC).apply(catalog(
                place("seeded", "coorg", "c1", "New", null),
                place("legacy", "coorg", "c1", "Legacy 2", null),
                place("edited", "coorg", "c1", "From file", null)), "v2");

        assertThat(r).isEqualTo(new CatalogSeeder.Result(true, 2, 2)); // 2 places written; destination + 1 place kept
        verify(destinations, never()).save(any());
        ArgumentCaptor<Place> saved = ArgumentCaptor.forClass(Place.class);
        verify(places, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Place::id).containsExactly("seeded", "legacy");
        verify(state).markApplied("catalog", "v2", NOW);
    }

    @Test
    void movedPlaceLosesItsOldCardOnly() {
        Place old = place("a", "coorg", "c1", "A", "seed");
        PlaceSummary oldCard = PlaceSummary.of(old);
        PlaceSummary adminCard = PlaceSummary.of(place("admin-made", "coorg", "c1", "Z", "admin@example.com"));
        when(places.findById("a")).thenReturn(Optional.of(old));
        when(summaries.findByDestinationId("coorg")).thenReturn(List.of(oldCard, adminCard));

        seeder(SeedMode.SYNC).apply(catalog(place("a", "coorg", "c2", "A", null)), "v2");

        verify(summaries).deleteAll(List.of(oldCard));
        verify(summaries, never()).deleteAll(eq(List.of(oldCard, adminCard)));
    }

    @Test
    void forceOverwritesEditedRows() {
        when(places.findById("edited")).thenReturn(Optional.of(place("edited", "coorg", "c1", "Mine", "admin@example.com")));

        CatalogSeeder.Result r = seeder(SeedMode.FORCE).apply(catalog(place("edited", "coorg", "c1", "File", null)), "v1");

        assertThat(r.keptEdited()).isZero();
        verify(places).save(any());
    }

    @Test
    void ifEmptySkipsWhenDestinationsExist() {
        when(destinations.count()).thenReturn(2L);
        assertThat(seeder(SeedMode.IF_EMPTY).apply(catalog(), "v1").applied()).isFalse();
    }

    @Test
    void offNeverWrites() {
        assertThat(seeder(SeedMode.OFF).apply(catalog(place("a", "coorg", "c1", "A", null)), "v1").applied()).isFalse();
        verify(places, never()).save(any());
    }

    @Test
    void parsesModesAndTreatsLegacyUpsertAsSafeSync() {
        assertThat(SeedMode.parse("upsert")).isEqualTo(SeedMode.SYNC);
        assertThat(SeedMode.parse(null)).isEqualTo(SeedMode.SYNC);
        assertThat(SeedMode.parse(" If-Empty ")).isEqualTo(SeedMode.IF_EMPTY);
        assertThat(SeedMode.parse("force")).isEqualTo(SeedMode.FORCE);
        assertThatThrownBy(() -> SeedMode.parse("always")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void versionIsContentHash() {
        assertThat(CatalogSeeder.sha256("a".getBytes())).isEqualTo(CatalogSeeder.sha256("a".getBytes()))
                .isNotEqualTo(CatalogSeeder.sha256("b".getBytes())).hasSize(64);
    }
}
