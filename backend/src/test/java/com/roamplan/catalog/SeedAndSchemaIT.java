package com.roamplan.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.SimpleStatement;
import com.roamplan.IntegrationTest;
import com.roamplan.config.SchemaTestAccess;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;

/** Schema migrations and the seeder's "never overwrite edits" rule, on real Cassandra. */
class SeedAndSchemaIT extends IntegrationTest {

    @Autowired
    CqlSession session;
    @Autowired
    CatalogSeeder seeder;
    @Autowired
    PlaceRepository places;
    @Autowired
    SeedStateStore state;
    @Autowired
    DestinationRepository destinations;
    @Autowired
    PlaceSummaryRepository summaries;

    private String keyspace() {
        return session.getKeyspace().orElseThrow().asInternal();
    }

    @Test
    void schemaHasEditTrackingColumnsAndRecordsTheAppliedSeed() {
        List<String> columns = session.execute(SimpleStatement.newInstance(
                        "SELECT column_name FROM system_schema.columns WHERE keyspace_name = ? AND table_name = 'places'",
                        keyspace())).all().stream().map(r -> r.getString("column_name")).toList();

        assertThat(columns).contains("updated_at", "updated_by");
        assertThat(state.appliedVersion(CatalogSeeder.SEED_NAME)).isPresent();
        assertThat(places.findById("abbey-falls").orElseThrow().updatedBy()).isEqualTo("seed");
    }

    @Test
    void addColumnIfMissingMigratesAnOldTableOnceAndIsThenANoOp() {
        session.execute("CREATE TABLE IF NOT EXISTS " + keyspace() + ".it_legacy (id text PRIMARY KEY, name text)");

        boolean first = SchemaTestAccess.addColumnIfMissing(session, keyspace(), "it_legacy", "updated_by", "text");
        boolean second = SchemaTestAccess.addColumnIfMissing(session, keyspace(), "it_legacy", "updated_by", "text");
        session.execute("INSERT INTO " + keyspace() + ".it_legacy (id, name, updated_by) VALUES ('a', 'A', 'x')");

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        session.execute("DROP TABLE " + keyspace() + ".it_legacy");
    }

    @Test
    void restartWithAnUnchangedSeedFileWritesNothing() throws Exception {
        Instant before = places.findById("rajas-seat").orElseThrow().updatedAt();

        seeder.run(new DefaultApplicationArguments());

        assertThat(places.findById("rajas-seat").orElseThrow().updatedAt()).isEqualTo(before);
    }

    @Test
    void changedSeedFileKeepsPlacesEditedInTheDatabase() {
        Place original = places.findById("madikeri-fort").orElseThrow();
        String appliedVersion = state.appliedVersion(CatalogSeeder.SEED_NAME).orElseThrow();
        try {
            // An editor changes the place (what the admin screen will do).
            places.save(new Place(original.id(), original.destinationId(), "Madikeri Fort (edited)", original.area(),
                    original.circuit(), original.tags(), original.crowd(), original.duration(), original.overview(),
                    original.whyFamous(), original.bestTime(), original.history(), original.historySourceUrl(),
                    original.notes(), original.mapQuery(), original.officialUrl(), original.nearby(),
                    original.photos(), original.hidden(), Instant.now(), com.roamplan.TestConstants.ADMIN_EMAIL));
            Place seededSibling = places.findById("abbey-falls").orElseThrow();

            // A new seed file arrives with the original content for both places.
            CatalogSeeder.Result result = seeder.apply(
                    new CatalogSeeder.Catalog(List.of(), List.of(original, seededSibling)), "it-new-version");

            assertThat(result.applied()).isTrue();
            assertThat(result.keptEdited()).isEqualTo(1);
            assertThat(places.findById("madikeri-fort").orElseThrow().name()).isEqualTo("Madikeri Fort (edited)");
            assertThat(places.findById("abbey-falls").orElseThrow().updatedBy()).isEqualTo("seed");
            assertThat(get("/api/places/madikeri-fort").body().get("place").get("name").asString())
                    .isEqualTo("Madikeri Fort (edited)");
            // the destination's cards are all still there (nothing wiped)
            assertThat(summaries.findByDestinationId("coorg")).hasSize(32);
        } finally {
            places.save(original);
            state.markApplied(CatalogSeeder.SEED_NAME, appliedVersion, Instant.now());
        }
    }

    @Test
    void seededDataIsConsistentAcrossTables() {
        long placeCards = summaries.findByDestinationId("coorg").size() + summaries.findByDestinationId("kerala-border").size();

        assertThat(destinations.count()).isEqualTo(2);
        assertThat(placeCards).isEqualTo(places.count()).isEqualTo(36);
    }
}
