package com.roamplan.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.roamplan.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** The catalogue as the website reads it: seeded into Cassandra, served by the API. */
class CatalogApiIT extends IntegrationTest {

    private static List<String> texts(JsonNode array, String field) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.get(field).asString()));
        return out;
    }

    @Test
    void listsSeededDestinations() {
        Response r = get("/api/destinations");

        assertThat(r.status()).isEqualTo(200);
        assertThat(texts(r.body(), "id")).containsExactlyInAnyOrder("coorg", "kerala-border");
        assertThat(get("/api/destinations/coorg").body().get("bestTime").asString()).isNotBlank();
    }

    @Test
    void listsPlacesOfADestinationGroupedByCircuit() {
        JsonNode coorg = get("/api/destinations/coorg/places").body();
        JsonNode kerala = get("/api/destinations/kerala-border/places").body();

        assertThat(coorg.size()).isEqualTo(32);
        assertThat(kerala.size()).isEqualTo(4);
        List<String> circuits = texts(coorg, "circuit");
        assertThat(circuits).isSortedAccordingTo(String::compareTo); // clustering order of the partition
        assertThat(texts(coorg, "id")).contains("abbey-falls", "rajas-seat");
    }

    @Test
    void filtersPlacesByCircuitAndSearchText() {
        String circuit = get("/api/places/abbey-falls").body().get("place").get("circuit").asString();

        JsonNode inCircuit = get("/api/destinations/coorg/places?circuit=" + circuit.replace(" ", "%20")
                .replace("&", "%26")).body();
        assertThat(texts(inCircuit, "circuit")).containsOnly(circuit).hasSizeGreaterThan(1);

        JsonNode search = get("/api/destinations/coorg/places?q=falls").body();
        assertThat(texts(search, "id")).contains("abbey-falls");
        assertThat(search.size()).isLessThan(32);
    }

    @Test
    void returnsFullPlaceDetailsWithNearbyPlaces() {
        Response r = get("/api/places/abbey-falls");

        assertThat(r.status()).isEqualTo(200);
        JsonNode place = r.body().get("place");
        assertThat(place.get("name").asString()).isEqualTo("Abbey Falls");
        assertThat(place.get("photos").size()).isBetween(3, 4);
        assertThat(place.get("photos").get(0).get("url").asString()).startsWith("https://").contains("wikimedia.org/");
        assertThat(place.get("history").asString()).isNotBlank();
        assertThat(place.get("updatedAt").asString()).isNotBlank();
        assertThat(place.has("updatedBy")).as("editor identity is never sent to clients").isFalse();
        assertThat(r.body().get("nearby").isArray()).isTrue();
    }

    @Test
    void fetchesSeveralPlacesById() {
        JsonNode places = get("/api/places?ids=abbey-falls,rajas-seat,does-not-exist").body();

        assertThat(texts(places, "id")).containsExactlyInAnyOrder("abbey-falls", "rajas-seat");
    }

    @Test
    void unknownIdsAnswerNotFoundAsProblemDetail() {
        Response place = get("/api/places/atlantis");
        Response destination = get("/api/destinations/atlantis/places");

        assertThat(place.status()).isEqualTo(404);
        assertThat(place.body().get("status").asInt()).isEqualTo(404);
        assertThat(place.body().get("detail").asString()).isNotBlank();
        assertThat(destination.status()).isEqualTo(404);
    }

    @Test
    void rootRedirectsToTheWebsite() {
        Response r = get("/");

        assertThat(r.status()).isEqualTo(302);
        assertThat(r.headers().get("location")).containsExactly(com.roamplan.TestConstants.SITE_URL);
    }

    @Test
    void healthIsUpAndOtherActuatorEndpointsAreHidden() {
        assertThat(get("/actuator/health").body().get("status").asString()).isEqualTo("UP");
        assertThat(get("/actuator/env").status()).isEqualTo(404);
    }
}
