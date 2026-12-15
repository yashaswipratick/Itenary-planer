package com.roamplan.catalog;

import static com.roamplan.TestConstants.ADMIN_EMAIL;
import static com.roamplan.TestConstants.FREE_PHOTO;
import static com.roamplan.TestConstants.NON_ADMIN_EMAIL;
import static com.roamplan.TestConstants.SEEDED_DESTINATION_ID;
import static com.roamplan.TestConstants.SOURCE_URL;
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

/** The content gaps list: what is missing, marking gaps "no free source", and that filling a gap removes it. */
class ContentGapsIT extends IntegrationTest {

    @Autowired
    PlaceRepository places;
    @Autowired
    PlaceSummaryRepository summaries;

    private static final String ADMIN = "Bearer " + TestGoogleTokens.token(ADMIN_EMAIL);
    private final List<String> created = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (String id : created) {
            delete("/api/admin/places/" + id + "/accepted-gaps/photos", "Authorization", ADMIN);
            delete("/api/admin/places/" + id + "/accepted-gaps/history", "Authorization", ADMIN);
            places.findById(id).ifPresent(p -> {
                summaries.deleteAll(summaries.findByDestinationId(p.destinationId()).stream()
                        .filter(s -> id.equals(s.id())).toList());
                places.delete(p);
            });
        }
    }

    private String newPlace() {
        String id = TEST_ID_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        created.add(id);
        Map<String, Object> b = new HashMap<>(Map.of("id", id, "destinationId", SEEDED_DESTINATION_ID,
                "name", "Gap Falls", "circuit", "Test circuit"));
        assertThat(post("/api/admin/places", b, "Authorization", ADMIN).status()).isEqualTo(201);
        return id;
    }

    private JsonNode item(String id) {
        for (JsonNode i : get("/api/admin/content-gaps", "Authorization", ADMIN).body()) {
            if (id.equals(i.path("id").asString())) {
                return i;
            }
        }
        return null;
    }

    @Test
    void listsWhatIsMissingAndForgetsGapsOnceFilled() {
        String id = newPlace();
        JsonNode item = item(id);
        assertThat(item).isNotNull();
        assertThat(item.path("entityType").asString()).isEqualTo("place");
        assertThat(item.path("destinationName").asString()).isNotBlank();
        assertThat(item.path("missing").findValuesAsString("gap")).containsExactly("PHOTOS", "HISTORY");
        assertThat(item.path("missing").get(1).path("detail").asString()).isEqualTo("No history or source");
        assertThat(item.path("accepted")).isEmpty();

        // history without a source is still a gap
        JsonNode place = get("/api/admin/places/" + id, "Authorization", ADMIN).body();
        Map<String, Object> edit = new HashMap<>(Map.of("name", "Gap Falls", "circuit", "Test circuit",
                "history", "Some history.", "expectedUpdatedAt", place.path("updatedAt").asString()));
        Response r = put("/api/admin/places/" + id, edit, "Authorization", ADMIN);
        assertThat(item(id).path("missing").get(1).path("detail").asString()).isEqualTo("History without a source");

        // filling both removes the place from the list
        edit.put("historySourceUrl", SOURCE_URL);
        edit.put("expectedUpdatedAt", r.body().path("updatedAt").asString());
        r = put("/api/admin/places/" + id, edit, "Authorization", ADMIN);
        assertThat(item(id).path("missing").findValuesAsString("gap")).containsExactly("PHOTOS");
        put("/api/admin/places/" + id + "/photos", Map.of("photos", List.of(Map.of("sourceUrl", FREE_PHOTO)),
                "expectedUpdatedAt", r.body().path("updatedAt").asString()), "Authorization", ADMIN);
        assertThat(item(id)).isNull();
    }

    @Test
    void gapsCanBeMarkedNoFreeSourceAndReopened() {
        String id = newPlace();
        String version = get("/api/admin/places/" + id, "Authorization", ADMIN).body().path("updatedAt").asString();
        String path = "/api/admin/places/" + id + "/accepted-gaps/photos";

        assertThat(put(path, Map.of(), "Authorization", ADMIN).status()).isEqualTo(204);
        assertThat(put(path, Map.of(), "Authorization", ADMIN).status()).as("again: no-op").isEqualTo(204);
        assertThat(item(id).path("accepted").toString()).contains("PHOTOS");
        assertThat(item(id).path("missing").findValuesAsString("gap")).as("still listed as missing")
                .containsExactly("PHOTOS", "HISTORY");
        // marking does not touch the place itself
        assertThat(get("/api/admin/places/" + id, "Authorization", ADMIN).body().path("updatedAt").asString())
                .isEqualTo(version);

        assertThat(delete(path, "Authorization", ADMIN).status()).isEqualTo(204);
        assertThat(item(id).path("accepted")).isEmpty();

        // recorded once each in the place's history (the repeated mark was a no-op)
        JsonNode history = get("/api/admin/places/" + id + "/changes", "Authorization", ADMIN).body();
        assertThat(history.findValuesAsString("action")).containsExactly("GAPS", "GAPS", "CREATED");
        assertThat(history.get(1).path("changes").get(0).path("after").asString()).isEqualTo("Photos");
        assertThat(history.get(0).path("changes").get(0).path("after").isNull()).isTrue();
    }

    @Test
    void checksAccessAndInput() {
        String id = newPlace();
        assertThat(get("/api/admin/content-gaps").status()).isEqualTo(401);
        assertThat(get("/api/admin/content-gaps", "Authorization", "Bearer " + TestGoogleTokens.token(NON_ADMIN_EMAIL))
                .status()).isEqualTo(403);
        assertThat(put("/api/admin/places/" + id + "/accepted-gaps/nonsense", Map.of(), "Authorization", ADMIN)
                .status()).isEqualTo(400);
        assertThat(put("/api/admin/places/it-no-such-place/accepted-gaps/photos", Map.of(), "Authorization", ADMIN)
                .status()).isEqualTo(404);
        assertThat(put("/api/admin/destinations/" + SEEDED_DESTINATION_ID + "/accepted-gaps/history", Map.of(),
                "Authorization", ADMIN).status()).isEqualTo(204);
        delete("/api/admin/destinations/" + SEEDED_DESTINATION_ID + "/accepted-gaps/history", "Authorization", ADMIN);
    }
}
