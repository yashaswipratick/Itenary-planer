package com.roamplan.catalog;

import static com.roamplan.TestConstants.ADMIN_EMAIL;
import static com.roamplan.TestConstants.NON_ADMIN_EMAIL;
import static com.roamplan.TestConstants.OTHER_SEEDED_DESTINATION_ID;
import static com.roamplan.TestConstants.SEEDED_DESTINATION_ID;
import static com.roamplan.TestConstants.SEEDED_PLACE_ID;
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

/** Admin catalogue editing end to end: API, Cassandra, and what the public site then shows. */
class AdminCatalogIT extends IntegrationTest {

    @Autowired
    DestinationRepository destinations;
    @Autowired
    PlaceRepository places;
    @Autowired
    PlaceSummaryRepository summaries;

    private final List<String> createdDestinations = new ArrayList<>();
    private final List<String> createdPlaces = new ArrayList<>();
    private final List<Place> placesToRestore = new ArrayList<>();
    private final List<Destination> destinationsToRestore = new ArrayList<>();

    private static String auth(String email) {
        return "Bearer " + TestGoogleTokens.token(email);
    }

    private static final String ADMIN = auth(ADMIN_EMAIL);

    private static String newId() {
        return TEST_ID_PREFIX + UUID.randomUUID().toString().substring(0, 8);
    }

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
        for (Place original : placesToRestore) {
            summaries.deleteAll(summaries.findByDestinationId(original.destinationId()).stream()
                    .filter(s -> original.id().equals(s.id())).toList());
            places.save(original);
            summaries.save(PlaceSummary.of(original));
        }
        destinationsToRestore.forEach(destinations::save);
    }

    // ------------------------------------------------------------------ helpers

    private Map<String, Object> destinationBody(String id, String name) {
        Map<String, Object> body = new HashMap<>();
        body.put("id", id);
        body.put("name", name);
        body.put("country", "India");
        body.put("state", "Test State");
        body.put("district", "Test District");
        body.put("tagline", "A tagline");
        body.put("summary", "A summary");
        body.put("bestTime", "October to March");
        return body;
    }

    private JsonNode createDestination(String name) {
        String id = newId();
        Response r = post("/api/admin/destinations", destinationBody(id, name), "Authorization", ADMIN);
        assertThat(r.status()).as("create destination").isEqualTo(201);
        assertThat(r.body().get("district").asString()).as("district is saved").isEqualTo("Test District");
        createdDestinations.add(id);
        return r.body();
    }

    private Map<String, Object> placeBody(String id, String destinationId, String name, String circuit) {
        Map<String, Object> body = new HashMap<>();
        body.put("id", id);
        body.put("destinationId", destinationId);
        body.put("name", name);
        body.put("area", "Somewhere");
        body.put("circuit", circuit);
        body.put("tags", List.of("Nature", " Nature ", "Views"));
        body.put("duration", "1–2 hours");
        body.put("overview", "Overview text");
        body.put("whyFamous", "Why it is famous");
        body.put("bestTime", "Winter");
        body.put("historySourceUrl", SOURCE_URL);
        return body;
    }

    private JsonNode createPlace(String destinationId, String name, String circuit) {
        String id = newId();
        Response r = post("/api/admin/places", placeBody(id, destinationId, name, circuit), "Authorization", ADMIN);
        assertThat(r.status()).as("create place: %s", r.body()).isEqualTo(201);
        createdPlaces.add(id);
        return r.body();
    }

    private static List<String> ids(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.get("id").asString()));
        return out;
    }

    // ------------------------------------------------------------------ access

    @Test
    void onlyAdminsMayEdit() {
        Map<String, Object> body = destinationBody(newId(), "Nope");

        assertThat(post("/api/admin/destinations", body).status()).isEqualTo(401);
        assertThat(post("/api/admin/destinations", body, "Authorization", auth(NON_ADMIN_EMAIL)).status())
                .isEqualTo(403);
        assertThat(get("/api/admin/places/" + SEEDED_PLACE_ID, "Authorization", auth(NON_ADMIN_EMAIL)).status())
                .isEqualTo(403);
    }

    // ------------------------------------------------------------------ create

    @Test
    void createdDestinationAndPlaceAppearOnThePublicSite() {
        JsonNode destination = createDestination("Test Valley");
        String destinationId = destination.get("id").asString();
        assertThat(destination.get("updatedAt").asString()).isNotBlank();
        assertThat(destination.has("updatedBy")).isFalse();

        JsonNode place = createPlace(destinationId, "Hidden Lake", "North circuit");

        assertThat(place.get("tags")).hasSize(2); // trimmed and de-duplicated
        assertThat(place.get("mapQuery").asString()).isEqualTo("Hidden Lake"); // defaults to the name
        assertThat(place.get("photos")).isEmpty();
        assertThat(ids(get("/api/destinations").body())).contains(destinationId);
        JsonNode cards = get("/api/destinations/" + destinationId + "/places").body();
        assertThat(ids(cards)).containsExactly(place.get("id").asString());
        assertThat(get("/api/places/" + place.get("id").asString()).body().get("place").get("name").asString())
                .isEqualTo("Hidden Lake");
        assertThat(places.findById(place.get("id").asString()).orElseThrow().updatedBy()).isEqualTo(ADMIN_EMAIL);
    }

    @Test
    void createRejectsDuplicatesUnknownDestinationsAndInvalidInput() {
        String destinationId = createDestination("Rules Valley").get("id").asString();
        String placeId = createPlace(destinationId, "First", "C").get("id").asString();

        assertThat(post("/api/admin/destinations", destinationBody(destinationId, "Again"), "Authorization", ADMIN)
                .status()).as("duplicate destination").isEqualTo(409);
        assertThat(post("/api/admin/places", placeBody(placeId, destinationId, "Again", "C"), "Authorization", ADMIN)
                .status()).as("duplicate place").isEqualTo(409);
        assertThat(post("/api/admin/places", placeBody(newId(), "it-missing", "X", "C"), "Authorization", ADMIN)
                .status()).as("unknown destination").isEqualTo(404);
        assertThat(post("/api/admin/destinations", destinationBody("Not A Slug", "X"), "Authorization", ADMIN)
                .status()).as("invalid id").isEqualTo(400);

        Map<String, Object> noName = placeBody(newId(), destinationId, " ", "C");
        assertThat(post("/api/admin/places", noName, "Authorization", ADMIN).status()).as("blank name").isEqualTo(400);

        Map<String, Object> badUrl = placeBody(newId(), destinationId, "X", "C");
        badUrl.put("officialUrl", "javascript:alert(1)");
        assertThat(post("/api/admin/places", badUrl, "Authorization", ADMIN).status()).as("bad URL").isEqualTo(400);

        Map<String, Object> foreignNearby = placeBody(newId(), destinationId, "X", "C");
        foreignNearby.put("nearby", List.of(SEEDED_PLACE_ID));
        assertThat(post("/api/admin/places", foreignNearby, "Authorization", ADMIN).status())
                .as("nearby in another destination").isEqualTo(400);

        String selfId = newId();
        Map<String, Object> selfNearby = placeBody(selfId, destinationId, "X", "C");
        selfNearby.put("nearby", List.of(selfId));
        assertThat(post("/api/admin/places", selfNearby, "Authorization", ADMIN).status())
                .as("nearby itself").isEqualTo(400);
    }

    // ------------------------------------------------------------------ edit

    @Test
    void editingASeededPlaceMovesItsCardKeepsPhotosAndIsNeverOverwrittenBySeed() {
        Place original = places.findById(SEEDED_PLACE_ID).orElseThrow();
        placesToRestore.add(original);
        JsonNode before = get("/api/admin/places/" + SEEDED_PLACE_ID, "Authorization", ADMIN).body();

        Map<String, Object> body = placeBody(null, null, "Abbey Falls (renamed)", "Zz test circuit");
        body.put("nearby", List.of("rajas-seat", "rajas-seat"));
        body.put("expectedUpdatedAt", before.get("updatedAt").asString());
        Response r = put("/api/admin/places/" + SEEDED_PLACE_ID, body, "Authorization", ADMIN);

        assertThat(r.status()).as("%s", r.body()).isEqualTo(200);
        assertThat(r.body().get("destinationId").asString()).isEqualTo(SEEDED_DESTINATION_ID); // null keeps it there
        assertThat(r.body().get("photos")).hasSize(original.photos().size());
        assertThat(r.body().get("nearby")).hasSize(1);
        List<PlaceSummary> cards = summaries.findByDestinationId(SEEDED_DESTINATION_ID).stream()
                .filter(s -> SEEDED_PLACE_ID.equals(s.id())).toList();
        assertThat(cards).singleElement().satisfies(c -> {
            assertThat(c.circuit()).isEqualTo("Zz test circuit");
            assertThat(c.name()).isEqualTo("Abbey Falls (renamed)");
            assertThat(c.photoCount()).isEqualTo(original.photos().size());
        });
        assertThat(places.findById(SEEDED_PLACE_ID).orElseThrow().updatedBy()).isEqualTo(ADMIN_EMAIL);
    }

    @Test
    void staleOrUnversionedEditsAreRefused() {
        String destinationId = createDestination("Lock Valley").get("id").asString();
        JsonNode place = createPlace(destinationId, "Locked", "C");
        String path = "/api/admin/places/" + place.get("id").asString();
        Map<String, Object> body = placeBody(null, null, "Edit one", "C");
        body.put("expectedUpdatedAt", place.get("updatedAt").asString());

        assertThat(put(path, body, "Authorization", ADMIN).status()).as("first edit").isEqualTo(200);
        body.put("name", "Edit two, from the same stale copy");
        assertThat(put(path, body, "Authorization", ADMIN).status()).as("stale edit").isEqualTo(409);
        body.remove("expectedUpdatedAt");
        assertThat(put(path, body, "Authorization", ADMIN).status()).as("no version").isEqualTo(400);
        assertThat(places.findById(place.get("id").asString()).orElseThrow().name()).isEqualTo("Edit one");
    }

    @Test
    void editingADestinationKeepsItsHeroPhoto() {
        Destination original = destinations.findById(OTHER_SEEDED_DESTINATION_ID).orElseThrow();
        destinationsToRestore.add(original);
        Map<String, Object> body = destinationBody(null, original.name() + " (edited)");
        body.put("expectedUpdatedAt", get("/api/destinations/" + OTHER_SEEDED_DESTINATION_ID).body()
                .get("updatedAt").asString());

        Response r = put("/api/admin/destinations/" + OTHER_SEEDED_DESTINATION_ID, body, "Authorization", ADMIN);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("id").asString()).isEqualTo(OTHER_SEEDED_DESTINATION_ID);
        assertThat(get("/api/destinations/" + OTHER_SEEDED_DESTINATION_ID).body().get("name").asString())
                .endsWith("(edited)");
        Destination saved = destinations.findById(OTHER_SEEDED_DESTINATION_ID).orElseThrow();
        assertThat(saved.heroPhoto()).isEqualTo(original.heroPhoto());
        assertThat(saved.updatedBy()).isEqualTo(ADMIN_EMAIL);
    }

    // ------------------------------------------------------------------ hide / show

    @Test
    void hiddenPlacesDisappearFromThePublicSiteButNotFromAdmin() {
        String destinationId = createDestination("Hide Valley").get("id").asString();
        JsonNode visible = createPlace(destinationId, "Stays", "C");
        JsonNode place = createPlace(destinationId, "Goes", "C");
        String id = place.get("id").asString();

        Response hidden = put("/api/admin/places/" + id + "/visibility",
                Map.of("hidden", true, "expectedUpdatedAt", place.get("updatedAt").asString()), "Authorization", ADMIN);

        assertThat(hidden.status()).isEqualTo(200);
        assertThat(ids(get("/api/destinations/" + destinationId + "/places").body()))
                .containsExactly(visible.get("id").asString());
        assertThat(get("/api/places/" + id).status()).isEqualTo(404);
        assertThat(ids(get("/api/places?ids=" + id + "," + visible.get("id").asString()).body()))
                .containsExactly(visible.get("id").asString());
        Response plan = post("/api/itineraries/plan", Map.of("destinationId", destinationId,
                "placeIds", List.of(id), "dayCount", 1));
        assertThat(plan.status()).as("cannot plan a hidden place").isBetween(400, 404);
        JsonNode adminCards = get("/api/admin/destinations/" + destinationId + "/places", "Authorization", ADMIN).body();
        assertThat(ids(adminCards)).contains(id, visible.get("id").asString());
        assertThat(get("/api/admin/places/" + id, "Authorization", ADMIN).body().get("hidden").asBoolean()).isTrue();

        Response shown = put("/api/admin/places/" + id + "/visibility",
                Map.of("hidden", false, "expectedUpdatedAt", hidden.body().get("updatedAt").asString()),
                "Authorization", ADMIN);
        assertThat(shown.status()).isEqualTo(200);
        assertThat(get("/api/places/" + id).status()).isEqualTo(200);
        assertThat(ids(get("/api/destinations/" + destinationId + "/places").body())).hasSize(2);
    }

    @Test
    void movingAPlaceKeepsItsIdAndPhotosAndUnlinksItFromThePlacesLeftBehind() {
        String from = createDestination("Move From").get("id").asString();
        String to = createDestination("Move To").get("id").asString();
        JsonNode mover = createPlace(from, "Mover", "Old circuit");
        JsonNode stays = createPlace(from, "Stays behind", "Old circuit");
        JsonNode there = createPlace(to, "Already there", "New circuit");
        String moverId = mover.get("id").asString();
        String staysId = stays.get("id").asString();
        String thereId = there.get("id").asString();

        Map<String, Object> link = placeBody(null, null, "Stays behind", "Old circuit");
        link.put("nearby", List.of(moverId));
        link.put("expectedUpdatedAt", stays.get("updatedAt").asString());
        assertThat(put("/api/admin/places/" + staysId, link, "Authorization", ADMIN).status()).isEqualTo(200);

        Map<String, Object> wrongNearby = placeBody(null, to, "Mover", "New circuit");
        wrongNearby.put("nearby", List.of(staysId));
        wrongNearby.put("expectedUpdatedAt", mover.get("updatedAt").asString());
        assertThat(put("/api/admin/places/" + moverId, wrongNearby, "Authorization", ADMIN).status())
                .as("nearby must be in the new destination").isEqualTo(400);
        Map<String, Object> nowhere = placeBody(null, newId(), "Mover", "New circuit");
        nowhere.put("expectedUpdatedAt", mover.get("updatedAt").asString());
        assertThat(put("/api/admin/places/" + moverId, nowhere, "Authorization", ADMIN).status())
                .as("unknown destination").isEqualTo(404);

        Map<String, Object> move = placeBody(null, to, "Mover", "New circuit");
        move.put("nearby", List.of(thereId));
        move.put("expectedUpdatedAt", mover.get("updatedAt").asString());
        Response r = put("/api/admin/places/" + moverId, move, "Authorization", ADMIN);

        assertThat(r.status()).as("%s", r.body()).isEqualTo(200);
        assertThat(r.body().get("destinationId").asString()).isEqualTo(to);
        assertThat(ids(get("/api/destinations/" + from + "/places").body())).containsExactly(staysId);
        assertThat(ids(get("/api/destinations/" + to + "/places").body())).containsExactlyInAnyOrder(moverId, thereId);
        assertThat(get("/api/places/" + moverId).body().get("place").get("destinationId").asString()).isEqualTo(to);
        assertThat(places.findById(staysId).orElseThrow().nearby()).as("unlinked").isEmpty();

        JsonNode moved = get("/api/admin/places/" + moverId + "/changes", "Authorization", ADMIN).body();
        assertThat(moved.get(0).get("action").asString()).isEqualTo("MOVED");
        JsonNode unlinked = get("/api/admin/places/" + staysId + "/changes", "Authorization", ADMIN).body();
        assertThat(unlinked.get(0).get("action").asString()).isEqualTo("EDITED");
    }

    @Test
    void oldNearbyLinksToAnotherDestinationAreDroppedOnSaveButNewOnesAreRefused() {
        String here = createDestination("Stale Here").get("id").asString();
        String there = createDestination("Stale There").get("id").asString();
        JsonNode place = createPlace(here, "Has an old link", "C");
        String id = place.get("id").asString();
        String elsewhere = createPlace(there, "Elsewhere", "C").get("id").asString();
        String alsoElsewhere = createPlace(there, "Also elsewhere", "C").get("id").asString();
        // older data: a nearby link to a place in another destination
        Place stored = places.findById(id).orElseThrow();
        places.save(new Place(stored.id(), stored.destinationId(), stored.name(), stored.area(), stored.circuit(),
                stored.tags(), stored.crowd(), stored.duration(), stored.overview(), stored.whyFamous(),
                stored.bestTime(), stored.history(), stored.historySourceUrl(), stored.notes(), stored.mapQuery(),
                stored.officialUrl(), List.of(elsewhere), stored.photos(), !stored.publiclyVisible(),
                stored.updatedAt(), stored.updatedBy()));

        Map<String, Object> addsAnother = placeBody(null, null, "Has an old link", "C");
        addsAnother.put("nearby", List.of(elsewhere, alsoElsewhere));
        addsAnother.put("expectedUpdatedAt", place.get("updatedAt").asString());
        assertThat(put("/api/admin/places/" + id, addsAnother, "Authorization", ADMIN).status())
                .as("a new link to another destination").isEqualTo(400);

        Map<String, Object> edit = placeBody(null, null, "Has an old link", "New circuit");
        edit.put("nearby", List.of(elsewhere));
        edit.put("expectedUpdatedAt", place.get("updatedAt").asString());
        Response r = put("/api/admin/places/" + id, edit, "Authorization", ADMIN);
        assertThat(r.status()).as("%s", r.body()).isEqualTo(200);
        assertThat(r.body().get("circuit").asString()).isEqualTo("New circuit");
        assertThat(r.body().get("nearby")).as("old link dropped").isEmpty();
    }
}
