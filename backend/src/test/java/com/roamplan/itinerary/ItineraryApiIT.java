package com.roamplan.itinerary;

import static org.assertj.core.api.Assertions.assertThat;

import com.roamplan.IntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Planning and saving trips through the API, stored in Cassandra, with anonymous X-Client-Id ownership. */
class ItineraryApiIT extends IntegrationTest {

    private static final String CLIENT = "X-Client-Id";

    private static String newClient() {
        return "it-" + UUID.randomUUID();
    }

    private JsonNode plan(List<String> placeIds, int days) {
        Response r = post("/api/itineraries/plan", Map.of(
                "destinationId", "coorg", "placeIds", placeIds, "dayCount", days,
                "dayStart", "09:00", "dayEnd", "18:00", "includeLunch", true));
        assertThat(r.status()).isEqualTo(200);
        return r.body();
    }

    private Map<String, Object> trip(String title, JsonNode days) {
        return Map.of("title", title, "destinationId", "coorg", "travellers", 2, "days", days);
    }

    @Test
    void plansSelectedPlacesOverDays() {
        JsonNode plan = plan(List.of("abbey-falls", "rajas-seat", "madikeri-fort", "talakaveri"), 2);

        JsonNode days = plan.get("days");
        assertThat(days.size()).isEqualTo(2);
        int stops = 0;
        for (JsonNode day : days) {
            stops += day.get("stops").size();
        }
        assertThat(stops).isEqualTo(4);
        assertThat(plan.get("warnings").isArray()).isTrue();
    }

    @Test
    void planningRejectsUnknownPlaces() {
        Response r = post("/api/itineraries/plan", Map.of(
                "destinationId", "coorg", "placeIds", List.of("atlantis"), "dayCount", 1));

        assertThat(r.status()).isBetween(400, 404);
    }

    @Test
    void savesListsUpdatesAndDeletesATripForItsOwnerOnly() {
        String owner = newClient();
        String stranger = newClient();
        JsonNode days = plan(List.of("abbey-falls", "rajas-seat"), 1).get("days");

        // create
        Response created = post("/api/itineraries", trip("IT trip", days), CLIENT, owner);
        assertThat(created.status()).isEqualTo(201);
        String id = created.body().get("id").asString();
        assertThat(created.body().get("editable").asBoolean()).isTrue();
        assertThat(created.body().has("ownerId")).as("owner id is never returned").isFalse();

        // listed for the owner only
        JsonNode mine = get("/api/itineraries", CLIENT, owner).body();
        assertThat(mine.size()).isEqualTo(1);
        assertThat(mine.get(0).get("stopCount").asInt()).isEqualTo(2);
        assertThat(get("/api/itineraries", CLIENT, stranger).body().size()).isZero();

        // anyone with the link can read it, but only the owner may edit
        Response shared = get("/api/itineraries/" + id, CLIENT, stranger);
        assertThat(shared.status()).isEqualTo(200);
        assertThat(shared.body().get("editable").asBoolean()).isFalse();
        assertThat(put("/api/itineraries/" + id, trip("Hijacked", days), CLIENT, stranger).status()).isEqualTo(403);
        assertThat(delete("/api/itineraries/" + id, CLIENT, stranger).status()).isEqualTo(403);

        // owner updates; the list follows
        Response updated = put("/api/itineraries/" + id, trip("IT trip, renamed", days), CLIENT, owner);
        assertThat(updated.status()).isEqualTo(200);
        assertThat(get("/api/itineraries", CLIENT, owner).body().get(0).get("title").asString())
                .isEqualTo("IT trip, renamed");

        // owner deletes; gone everywhere
        assertThat(delete("/api/itineraries/" + id, CLIENT, owner).status()).isEqualTo(204);
        assertThat(get("/api/itineraries/" + id, CLIENT, owner).status()).isEqualTo(404);
        assertThat(get("/api/itineraries", CLIENT, owner).body().size()).isZero();
    }

    @Test
    void rejectsInvalidTrips() {
        String owner = newClient();

        Response noDays = post("/api/itineraries", Map.of("title", "x", "destinationId", "coorg", "days", List.of()),
                CLIENT, owner);
        Response noTitle = post("/api/itineraries", Map.of("destinationId", "coorg",
                "days", plan(List.of("abbey-falls"), 1).get("days")), CLIENT, owner);

        assertThat(noDays.status()).isEqualTo(400);
        assertThat(noTitle.status()).isEqualTo(400);
        assertThat(get("/api/itineraries", CLIENT, owner).body().size()).isZero();
    }
}
