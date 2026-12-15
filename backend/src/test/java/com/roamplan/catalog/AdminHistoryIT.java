package com.roamplan.catalog;

import static com.roamplan.TestConstants.ADMIN_EMAIL;
import static com.roamplan.TestConstants.FREE_PHOTO;
import static com.roamplan.TestConstants.NON_ADMIN_EMAIL;
import static com.roamplan.TestConstants.SECOND_ADMIN_EMAIL;
import static com.roamplan.TestConstants.SEEDED_DESTINATION_ID;
import static com.roamplan.TestConstants.TEST_ID_PREFIX;
import static org.assertj.core.api.Assertions.assertThat;

import com.roamplan.IntegrationTest;
import com.roamplan.TestGoogleTokens;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Edit history: every admin write is recorded with who, when and what changed; only admins can read it. */
class AdminHistoryIT extends IntegrationTest {

    @Autowired
    DestinationRepository destinations;
    @Autowired
    PlaceRepository places;
    @Autowired
    PlaceSummaryRepository summaries;

    private static final String ADMIN = "Bearer " + TestGoogleTokens.token(ADMIN_EMAIL);
    private static final String SECOND_ADMIN = "Bearer " + TestGoogleTokens.token(SECOND_ADMIN_EMAIL);
    private final List<String> createdPlaces = new ArrayList<>();
    private final List<String> createdDestinations = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (String id : createdPlaces) {
            places.findById(id).ifPresent(p -> {
                summaries.deleteAll(summaries.findByDestinationId(p.destinationId()).stream()
                        .filter(s -> id.equals(s.id())).toList());
                places.delete(p);
            });
        }
        createdDestinations.forEach(destinations::deleteById);
    }

    private Map<String, Object> placeBody(String id, String name, String circuit, String version) {
        Map<String, Object> b = new HashMap<>();
        b.put("id", id);
        b.put("destinationId", SEEDED_DESTINATION_ID);
        b.put("name", name);
        b.put("circuit", circuit);
        b.put("overview", "An overview");
        b.put("expectedUpdatedAt", version);
        return b;
    }

    private static String version(Response r) {
        return r.body().path("updatedAt").asString();
    }

    @Test
    void everyPlaceEditIsRecordedNewestFirst() {
        String id = TEST_ID_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        createdPlaces.add(id);
        Response created = post("/api/admin/places", placeBody(id, "History Falls", "North", null),
                "Authorization", ADMIN);
        assertThat(created.status()).isEqualTo(201);
        Response edited = put("/api/admin/places/" + id, placeBody(id, "History Falls", "South", version(created)),
                "Authorization", SECOND_ADMIN);
        assertThat(edited.status()).isEqualTo(200);
        // saving again with nothing changed is not a change
        Response same = put("/api/admin/places/" + id, placeBody(id, "History Falls", "South", version(edited)),
                "Authorization", ADMIN);
        assertThat(same.status()).isEqualTo(200);
        Response hidden = put("/api/admin/places/" + id + "/visibility",
                Map.of("hidden", true, "expectedUpdatedAt", version(same)), "Authorization", ADMIN);
        Response photos = put("/api/admin/places/" + id + "/photos", Map.of("photos",
                List.of(Map.of("sourceUrl", FREE_PHOTO)), "expectedUpdatedAt", version(hidden)), "Authorization", ADMIN);
        assertThat(photos.status()).isEqualTo(200);

        JsonNode history = get("/api/admin/places/" + id + "/changes", "Authorization", ADMIN).body();
        assertThat(history.findValuesAsString("action")).containsExactly("PHOTOS", "HIDDEN", "EDITED", "CREATED");
        assertThat(history.findValuesAsString("editor"))
                .containsExactly(ADMIN_EMAIL, ADMIN_EMAIL, SECOND_ADMIN_EMAIL, ADMIN_EMAIL);
        assertThat(history.get(0).path("at").asString()).isEqualTo(version(photos));
        assertThat(history.get(0).path("entityName").asString()).isEqualTo("History Falls");
        assertThat(history.get(0).path("destinationId").asString()).isEqualTo(SEEDED_DESTINATION_ID);

        JsonNode edit = history.get(2).path("changes");
        assertThat(edit).hasSize(1);
        assertThat(edit.get(0).path("field").asString()).isEqualTo("circuit");
        assertThat(edit.get(0).path("before").asString()).isEqualTo("North");
        assertThat(edit.get(0).path("after").asString()).isEqualTo("South");
        assertThat(history.get(1).path("changes").get(0).path("after").asString()).isEqualTo("Hidden");
        assertThat(history.get(0).path("changes").get(0).path("after").asString()).contains(FREE_PHOTO);
        assertThat(history.get(3).path("changes").findValuesAsString("field")).contains("name", "circuit");

        // the same changes appear among the recent ones, and the limit applies
        JsonNode recent = get("/api/admin/changes?limit=200", "Authorization", ADMIN).body();
        List<JsonNode> mine = new ArrayList<>();
        recent.forEach(c -> {
            if (id.equals(c.path("entityId").asString())) {
                mine.add(c);
            }
        });
        assertThat(mine).extracting(c -> c.path("action").asString()).containsExactly("PHOTOS", "HIDDEN", "EDITED", "CREATED");
        assertThat(get("/api/admin/places/" + id + "/changes?limit=2", "Authorization", ADMIN).body()).hasSize(2);

        // history is never public
        assertThat(get("/api/places/" + id).status()).as("hidden place").isEqualTo(404);
        assertThat(get("/api/destinations/" + SEEDED_DESTINATION_ID).body().toString()).doesNotContain(ADMIN_EMAIL);
    }

    @Test
    void destinationEditsAndHeroPhotosAreRecorded() {
        String id = TEST_ID_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        createdDestinations.add(id);
        Map<String, Object> body = new HashMap<>(Map.of("id", id, "name", "History Hills", "country", "India"));
        Response created = post("/api/admin/destinations", body, "Authorization", ADMIN);
        assertThat(created.status()).isEqualTo(201);
        body.put("tagline", "Misty");
        body.put("expectedUpdatedAt", version(created));
        Response edited = put("/api/admin/destinations/" + id, body, "Authorization", ADMIN);
        Response hero = put("/api/admin/destinations/" + id + "/hero-photo", Map.of("photo",
                Map.of("sourceUrl", FREE_PHOTO), "expectedUpdatedAt", version(edited)), "Authorization", ADMIN);
        assertThat(hero.status()).isEqualTo(200);

        JsonNode history = get("/api/admin/destinations/" + id + "/changes", "Authorization", ADMIN).body();
        assertThat(history.findValuesAsString("action")).containsExactly("HERO_PHOTO", "EDITED", "CREATED");
        assertThat(history.get(1).path("changes").get(0).path("field").asString()).isEqualTo("tagline");
        assertThat(history.get(1).path("changes").get(0).has("before")).isTrue();
        assertThat(history.get(1).path("changes").get(0).path("before").isNull()).isTrue();
    }

    @Test
    void historyIsForAdminsOnlyAndChecksItsInput() {
        assertThat(get("/api/admin/changes").status()).isEqualTo(401);
        assertThat(get("/api/admin/changes", "Authorization", "Bearer " + TestGoogleTokens.token(NON_ADMIN_EMAIL))
                .status()).isEqualTo(403);
        assertThat(get("/api/admin/changes?limit=0", "Authorization", ADMIN).status()).isEqualTo(400);
        assertThat(get("/api/admin/changes?limit=201", "Authorization", ADMIN).status()).isEqualTo(400);
        assertThat(get("/api/admin/places/it-no-such-place/changes", "Authorization", ADMIN).status()).isEqualTo(404);
        assertThat(get("/api/admin/destinations/it-no-such-destination/changes", "Authorization", ADMIN).status())
                .isEqualTo(404);
    }
}
