package com.roamplan.catalog;

import static com.roamplan.TestConstants.ADMIN_EMAIL;
import static com.roamplan.TestConstants.ARTICLE_PHOTO;
import static com.roamplan.TestConstants.FINDABLE_PLACE_NAME;
import static com.roamplan.TestConstants.LEAD_PHOTO;
import static com.roamplan.TestConstants.SEARCH_PHOTO;
import static com.roamplan.TestConstants.TEST_ID_PREFIX;
import static com.roamplan.TestConstants.COMMONS_FILE_PAGES;
import static com.roamplan.TestConstants.COMMONS_IMAGES;
import static com.roamplan.TestConstants.COMMONS_USER_AGENT;
import static com.roamplan.TestConstants.DRAWING;
import static com.roamplan.TestConstants.FAILING_FILE;
import static com.roamplan.TestConstants.FREE_LICENCE;
import static com.roamplan.TestConstants.FREE_PHOTO;
import static com.roamplan.TestConstants.MISSING_FILE;
import static com.roamplan.TestConstants.NON_ADMIN_EMAIL;
import static com.roamplan.TestConstants.NON_FREE_PHOTO;
import static com.roamplan.TestConstants.PHOTO_AUTHOR;
import static com.roamplan.TestConstants.PHOTO_DESCRIPTION;
import static com.roamplan.TestConstants.SECOND_FREE_PHOTO;
import static com.roamplan.TestConstants.SEEDED_DESTINATION_ID;
import static com.roamplan.TestConstants.SEEDED_PLACE_ID;
import static com.roamplan.TestConstants.TINY_PHOTO;
import static org.assertj.core.api.Assertions.assertThat;

import com.roamplan.IntegrationTest;
import com.roamplan.StubCommons;
import com.roamplan.TestGoogleTokens;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Photos as Commons links: lookup, ordering, cover, removal and hero photos, against a stub Commons API. */
class AdminPhotosIT extends IntegrationTest {

    @Autowired
    DestinationRepository destinations;
    @Autowired
    PlaceRepository places;
    @Autowired
    PlaceSummaryRepository summaries;

    private static final String ADMIN = "Bearer " + TestGoogleTokens.token(ADMIN_EMAIL);
    private final List<Place> placesToRestore = new ArrayList<>();
    private final List<Destination> destinationsToRestore = new ArrayList<>();

    private final List<String> createdPlaces = new ArrayList<>();

    @AfterEach
    void restore() {
        for (String id : createdPlaces) {
            places.findById(id).ifPresent(p -> {
                summaries.deleteAll(summaries.findByDestinationId(p.destinationId()).stream()
                        .filter(s -> id.equals(s.id())).toList());
                places.delete(p);
            });
        }
        for (Place original : placesToRestore) {
            summaries.deleteAll(summaries.findByDestinationId(original.destinationId()).stream()
                    .filter(s -> original.id().equals(s.id())).toList());
            places.save(original);
            summaries.save(PlaceSummary.of(original));
        }
        destinationsToRestore.forEach(destinations::save);
    }

    private Response lookup(String link) {
        return post("/api/admin/photos/lookup", Map.of("link", link), "Authorization", ADMIN);
    }

    private static Map<String, Object> item(String sourceUrl, String caption) {
        Map<String, Object> m = new HashMap<>();
        m.put("sourceUrl", sourceUrl);
        m.put("caption", caption);
        return m;
    }

    private static String page(String title) {
        return COMMONS_FILE_PAGES + title.replace(' ', '_');
    }

    @Test
    void lookupIsForAdminsOnly() {
        assertThat(post("/api/admin/photos/lookup", Map.of("link", FREE_PHOTO)).status()).isEqualTo(401);
        assertThat(post("/api/admin/photos/lookup", Map.of("link", FREE_PHOTO),
                "Authorization", "Bearer " + TestGoogleTokens.token(NON_ADMIN_EMAIL)).status()).isEqualTo(403);
    }

    @Test
    void lookupReturnsTheImageWithItsAuthorAndLicence() {
        Response r = lookup(page(FREE_PHOTO) + "?uselang=en");
        assertThat(r.status()).isEqualTo(200);
        String name = FREE_PHOTO.substring(5).replace(' ', '_');
        assertThat(r.body().path("url").asString()).isEqualTo(COMMONS_IMAGES + name + "/960px-" + name);
        assertThat(r.body().path("sourceUrl").asString()).isEqualTo(page(FREE_PHOTO));
        assertThat(r.body().path("credit").asString()).isEqualTo(PHOTO_AUTHOR);
        assertThat(r.body().path("license").asString()).isEqualTo(FREE_LICENCE);
        assertThat(r.body().path("caption").asString()).isEqualTo(PHOTO_DESCRIPTION + " & its pool");
        assertThat(StubCommons.userAgents()).isNotEmpty().allMatch(COMMONS_USER_AGENT::equals);

        // no description: the caption falls back to the file name
        assertThat(lookup(SECOND_FREE_PHOTO).body().path("caption").asString()).isEqualTo("It second photo");
    }

    @Test
    void lookupRefusesWhatCannotBeShown() {
        for (String bad : List.of(NON_FREE_PHOTO, TINY_PHOTO, DRAWING, MISSING_FILE, "https://example.test/page")) {
            Response r = lookup(bad);
            assertThat(r.status()).as(bad).isEqualTo(400);
            assertThat(r.body().path("detail").asString()).as(bad).isNotBlank();
        }
        assertThat(lookup(NON_FREE_PHOTO).body().path("detail").asString()).contains("Fair use");
        assertThat(lookup(FAILING_FILE).status()).isEqualTo(502);
    }

    @Test
    void photosCanBeAddedReorderedCaptionedAndRemoved() {
        Place original = places.findById(SEEDED_PLACE_ID).orElseThrow();
        placesToRestore.add(original);
        assertThat(original.photos()).as("seed gives the place photos").hasSizeGreaterThanOrEqualTo(2);
        Photo first = original.photos().get(0);
        Photo second = original.photos().get(1);
        int askedBefore = StubCommons.titlesAsked().size();

        // new photo first (the cover), then the old second with a new caption; the old first is removed
        List<Map<String, Object>> list = List.of(item(page(FREE_PHOTO), null), item(second.sourceUrl(), "  My caption "));
        Response r = put("/api/admin/places/" + SEEDED_PLACE_ID + "/photos",
                Map.of("photos", list, "expectedUpdatedAt", original.updatedAt().toString()), "Authorization", ADMIN);
        assertThat(r.status()).isEqualTo(200);
        assertThat(StubCommons.titlesAsked().subList(askedBefore, StubCommons.titlesAsked().size()))
                .as("only the new photo is looked up").containsExactly(FREE_PHOTO);

        JsonNode pub = get("/api/places/" + SEEDED_PLACE_ID).body().path("place");
        assertThat(pub.path("photos")).hasSize(2);
        assertThat(pub.path("photos").get(0).path("credit").asString()).isEqualTo(PHOTO_AUTHOR);
        assertThat(pub.path("photos").get(1).path("url").asString()).isEqualTo(second.url());
        assertThat(pub.path("photos").get(1).path("caption").asString()).isEqualTo("My caption");
        assertThat(pub.path("photos").findValuesAsString("sourceUrl")).doesNotContain(first.sourceUrl());

        JsonNode card = cardOf(SEEDED_DESTINATION_ID, SEEDED_PLACE_ID);
        assertThat(card.path("photoCount").asInt()).isEqualTo(2);
        assertThat(card.path("coverPhoto").path("sourceUrl").asString()).isEqualTo(page(FREE_PHOTO));

        // the old version is now stale
        Response stale = put("/api/admin/places/" + SEEDED_PLACE_ID + "/photos",
                Map.of("photos", List.of(), "expectedUpdatedAt", original.updatedAt().toString()), "Authorization", ADMIN);
        assertThat(stale.status()).isEqualTo(409);

        // remove them all
        String version = r.body().path("updatedAt").asString();
        Response empty = put("/api/admin/places/" + SEEDED_PLACE_ID + "/photos",
                Map.of("photos", List.of(), "expectedUpdatedAt", version), "Authorization", ADMIN);
        assertThat(empty.status()).isEqualTo(200);
        assertThat(get("/api/places/" + SEEDED_PLACE_ID).body().path("place").path("photos")).isEmpty();
        assertThat(cardOf(SEEDED_DESTINATION_ID, SEEDED_PLACE_ID).path("photoCount").asInt()).isZero();
    }

    @Test
    void photoListsAreChecked() {
        Place original = places.findById(SEEDED_PLACE_ID).orElseThrow();
        String version = original.updatedAt().toString();
        String path = "/api/admin/places/" + SEEDED_PLACE_ID + "/photos";

        Response twice = put(path, Map.of("photos", List.of(item(FREE_PHOTO, null), item(page(FREE_PHOTO), null)),
                "expectedUpdatedAt", version), "Authorization", ADMIN);
        assertThat(twice.status()).isEqualTo(400);
        Response refused = put(path, Map.of("photos", List.of(item(NON_FREE_PHOTO, null)),
                "expectedUpdatedAt", version), "Authorization", ADMIN);
        assertThat(refused.status()).isEqualTo(400);
        assertThat(places.findById(SEEDED_PLACE_ID).orElseThrow().photos()).as("nothing saved")
                .isEqualTo(original.photos());
    }

    @Test
    void destinationHeroPhotoCanBeSetAndRemoved() {
        Destination original = destinations.findById(SEEDED_DESTINATION_ID).orElseThrow();
        destinationsToRestore.add(original);
        String path = "/api/admin/destinations/" + SEEDED_DESTINATION_ID + "/hero-photo";

        Response set = put(path, Map.of("photo", item(SECOND_FREE_PHOTO, "Hills at dawn"),
                "expectedUpdatedAt", original.updatedAt().toString()), "Authorization", ADMIN);
        assertThat(set.status()).isEqualTo(200);
        JsonNode hero = get("/api/destinations/" + SEEDED_DESTINATION_ID).body().path("heroPhoto");
        assertThat(hero.path("license").asString()).isEqualTo("CC0");
        assertThat(hero.path("caption").asString()).isEqualTo("Hills at dawn");
        assertThat(get("/api/destinations/" + SEEDED_DESTINATION_ID).body().path("name").asString())
                .isEqualTo(original.name());

        Map<String, Object> remove = new HashMap<>();
        remove.put("photo", null);
        remove.put("expectedUpdatedAt", set.body().path("updatedAt").asString());
        assertThat(put(path, remove, "Authorization", ADMIN).status()).isEqualTo(200);
        assertThat(get("/api/destinations/" + SEEDED_DESTINATION_ID).body().path("heroPhoto").isNull()).isTrue();
    }

    private JsonNode cardOf(String destinationId, String placeId) {
        for (JsonNode card : get("/api/destinations/" + destinationId + "/places").body()) {
            if (placeId.equals(card.path("id").asString())) {
                return card;
            }
        }
        throw new AssertionError("no card for " + placeId);
    }

    @Test
    void findPhotosSuggestsFreePhotosAboutThePlaceBestFirst() {
        String id = TEST_ID_PREFIX + "zorbo-" + java.util.UUID.randomUUID().toString().substring(0, 6);
        createdPlaces.add(id);
        Map<String, Object> body = new HashMap<>();
        body.put("id", id);
        body.put("destinationId", SEEDED_DESTINATION_ID);
        body.put("name", FINDABLE_PLACE_NAME);
        body.put("circuit", "Test circuit");
        Response created = post("/api/admin/places", body, "Authorization", ADMIN);
        assertThat(created.status()).isEqualTo(201);
        String path = "/api/admin/places/" + id + "/photo-suggestions";

        assertThat(get(path).status()).isEqualTo(401);
        Response r = get(path, "Authorization", ADMIN);
        assertThat(r.status()).isEqualTo(200);
        // lead image, then the article's other photo, then the search hit; logo, map, non-free and
        // unrelated files are left out
        assertThat(r.body().findValuesAsString("sourceUrl"))
                .containsExactly(page(LEAD_PHOTO), page(ARTICLE_PHOTO), page(SEARCH_PHOTO));
        assertThat(r.body().get(0).path("foundIn").asString()).contains("main image");
        assertThat(r.body().get(0).path("photo").path("license").asString()).isEqualTo("CC BY 4.0");

        // once the lead photo is added it is no longer suggested
        Response saved = put("/api/admin/places/" + id + "/photos", Map.of("photos", List.of(item(LEAD_PHOTO, null)),
                "expectedUpdatedAt", created.body().path("updatedAt").asString()), "Authorization", ADMIN);
        assertThat(saved.status()).isEqualTo(200);
        assertThat(get(path, "Authorization", ADMIN).body().findValuesAsString("sourceUrl"))
                .containsExactly(page(ARTICLE_PHOTO), page(SEARCH_PHOTO));
    }

    @Test
    void findPhotosForADestinationWithNothingFoundIsEmpty() {
        Response r = get("/api/admin/destinations/" + SEEDED_DESTINATION_ID + "/photo-suggestions",
                "Authorization", ADMIN);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().isArray()).isTrue();
        assertThat(r.body()).isEmpty();
    }
}
