package com.roamplan.catalog;

import com.roamplan.catalog.AdminCatalogDtos.DestinationInput;
import com.roamplan.catalog.AdminCatalogDtos.PlaceInput;
import com.roamplan.common.ConflictException;
import com.roamplan.common.NotFoundException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Admin edits of the catalogue. Every write is stamped with the editor and time (so the seeder never overwrites it)
 * and keeps the denormalised places_by_destination cards in step with the places table. Photos are not changed here.
 */
@Service
public class CatalogAdminService {

    private final DestinationRepository destinations;
    private final PlaceRepository places;
    private final PlaceSummaryRepository summaries;
    private final Clock clock;

    @Autowired
    public CatalogAdminService(DestinationRepository destinations, PlaceRepository places,
                               PlaceSummaryRepository summaries) {
        this(destinations, places, summaries, Clock.systemUTC());
    }

    CatalogAdminService(DestinationRepository destinations, PlaceRepository places, PlaceSummaryRepository summaries,
                        Clock clock) {
        this.destinations = destinations;
        this.places = places;
        this.summaries = summaries;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- reads (hidden places included)

    public List<PlaceSummary> listPlaces(String destinationId) {
        requireDestination(destinationId);
        return summaries.findByDestinationId(destinationId);
    }

    public Place getPlace(String id) {
        return places.findById(id).orElseThrow(() -> new NotFoundException("Unknown place: " + id));
    }

    // ---------------------------------------------------------------- destinations

    public Destination createDestination(DestinationInput in, String editor) {
        String id = required(in.id(), "id");
        if (destinations.existsById(id)) {
            throw new ConflictException("A destination with id '" + id + "' already exists");
        }
        return destinations.save(destination(id, in, null, editor));
    }

    public Destination updateDestination(String id, DestinationInput in, String editor) {
        Destination current = requireDestination(id);
        checkNotStale(current.updatedAt(), in.expectedUpdatedAt(), "destination");
        return destinations.save(destination(id, in, current.heroPhoto(), editor));
    }

    private Destination destination(String id, DestinationInput in, Photo heroPhoto, String editor) {
        return new Destination(id, text(in.name()), text(in.country()), text(in.state()), text(in.tagline()),
                text(in.summary()), text(in.bestTime()), url(in.historySourceUrl(), "historySourceUrl"), heroPhoto,
                now(), editor);
    }

    // ---------------------------------------------------------------- places

    public Place createPlace(PlaceInput in, String editor) {
        String id = required(in.id(), "id");
        String destinationId = required(in.destinationId(), "destinationId");
        requireDestination(destinationId);
        if (places.existsById(id)) {
            throw new ConflictException("A place with id '" + id + "' already exists");
        }
        Place place = place(id, destinationId, in, List.of(), Boolean.TRUE.equals(in.hidden()), editor);
        places.save(place);
        summaries.save(PlaceSummary.of(place));
        return place;
    }

    public Place updatePlace(String id, PlaceInput in, String editor) {
        Place current = getPlace(id);
        checkNotStale(current.updatedAt(), in.expectedUpdatedAt(), "place");
        boolean hidden = in.hidden() == null ? !current.publiclyVisible() : in.hidden();
        Place updated = place(id, current.destinationId(), in, current.photos(), hidden, editor);
        return replace(current, updated);
    }

    public Place setHidden(String id, boolean hidden, Instant expectedUpdatedAt, String editor) {
        Place current = getPlace(id);
        checkNotStale(current.updatedAt(), expectedUpdatedAt, "place");
        Place updated = new Place(current.id(), current.destinationId(), current.name(), current.area(),
                current.circuit(), current.tags(), current.crowd(), current.duration(), current.overview(),
                current.whyFamous(), current.bestTime(), current.history(), current.historySourceUrl(),
                current.notes(), current.mapQuery(), current.officialUrl(), current.nearby(), current.photos(),
                hidden, now(), editor);
        return replace(current, updated);
    }

    private Place place(String id, String destinationId, PlaceInput in, List<Photo> photos, boolean hidden,
                        String editor) {
        String name = text(in.name());
        String mapQuery = text(in.mapQuery());
        return new Place(id, destinationId, name, text(in.area()), text(in.circuit()), list(in.tags()),
                text(in.crowd()), text(in.duration()), text(in.overview()), text(in.whyFamous()), text(in.bestTime()),
                text(in.history()), url(in.historySourceUrl(), "historySourceUrl"), text(in.notes()),
                mapQuery == null ? name : mapQuery, url(in.officialUrl(), "officialUrl"),
                nearby(id, destinationId, in.nearby()), photos, hidden, now(), editor);
    }

    /** Saves the place and swaps its card (the card's key includes circuit and name, which may have changed). */
    private Place replace(Place current, Place updated) {
        places.save(updated);
        List<PlaceSummary> stale = summaries.findByDestinationId(current.destinationId()).stream()
                .filter(s -> current.id().equals(s.id())).toList();
        if (!stale.isEmpty()) {
            summaries.deleteAll(stale);
        }
        summaries.save(PlaceSummary.of(updated));
        return updated;
    }

    /** Nearby ids must be other existing places of the same destination; duplicates are dropped. */
    private List<String> nearby(String placeId, String destinationId, List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<String> wanted = new LinkedHashSet<>(ids);
        if (wanted.contains(placeId)) {
            throw new IllegalArgumentException("A place cannot be nearby itself");
        }
        Map<String, String> found = places.findAllById(wanted).stream()
                .collect(Collectors.toMap(Place::id, Place::destinationId));
        List<String> invalid = wanted.stream().filter(n -> !destinationId.equals(found.get(n))).toList();
        if (!invalid.isEmpty()) {
            throw new IllegalArgumentException("Nearby places must exist in the same destination: "
                    + String.join(", ", invalid));
        }
        return List.copyOf(wanted);
    }

    // ---------------------------------------------------------------- helpers

    private Destination requireDestination(String id) {
        return destinations.findById(id).orElseThrow(() -> new NotFoundException("Unknown destination: " + id));
    }

    /** Optimistic locking: refuse an edit that started from an older version than the one stored. */
    static void checkNotStale(Instant stored, Instant expected, String what) {
        if (expected == null) {
            throw new IllegalArgumentException("expectedUpdatedAt is required when editing a " + what);
        }
        if (stored != null && !stored.truncatedTo(ChronoUnit.MILLIS).equals(expected.truncatedTo(ChronoUnit.MILLIS))) {
            throw new ConflictException("This " + what + " was changed by someone else since you opened it. "
                    + "Reload to see the latest version.");
        }
    }

    /** Cassandra stores milliseconds: truncate so what we return equals what is read back later. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MILLIS);
    }

    private static String required(String value, String field) {
        String v = text(value);
        if (v == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return v;
    }

    /** Trimmed text; blank becomes null so empty fields are not stored as "". */
    static String text(String value) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        return v.isEmpty() ? null : v;
    }

    private static List<String> list(List<String> values) {
        return values == null ? List.of()
                : values.stream().map(CatalogAdminService::text).filter(Objects::nonNull).distinct().toList();
    }

    /** Optional absolute http(s) URL. */
    static String url(String value, String field) {
        String v = text(value);
        if (v == null) {
            return null;
        }
        try {
            URI uri = URI.create(v);
            if (("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) && uri.getHost() != null) {
                return v;
            }
        } catch (IllegalArgumentException e) {
            // fall through
        }
        throw new IllegalArgumentException(field + " must be an absolute http(s) URL");
    }
}
