package com.roamplan.catalog;

import com.roamplan.catalog.AdminCatalogDtos.DestinationInput;
import com.roamplan.catalog.AdminCatalogDtos.PhotoItem;
import com.roamplan.catalog.AdminCatalogDtos.PlaceInput;
import com.roamplan.common.ConflictException;
import com.roamplan.common.NotFoundException;
import com.roamplan.history.ChangeHistory;
import com.roamplan.history.ChangeHistory.Action;
import com.roamplan.history.Changes;
import com.roamplan.photos.CommonsClient;
import com.roamplan.photos.CommonsLinks;
import com.roamplan.photos.PhotoFinder;
import com.roamplan.photos.PhotoFinder.Suggestion;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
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
 * and keeps the denormalised places_by_destination cards in step with the places table. Photos are links to
 * Wikimedia Commons, looked up on the server so only freely licensed files with their attribution are stored.
 */
@Service
public class CatalogAdminService {

    private final DestinationRepository destinations;
    private final PlaceRepository places;
    private final PlaceSummaryRepository summaries;
    private final CommonsClient commons;
    private final PhotoFinder finder;
    private final ChangeHistory history;
    private final Clock clock;

    @Autowired
    public CatalogAdminService(DestinationRepository destinations, PlaceRepository places,
                               PlaceSummaryRepository summaries, CommonsClient commons, PhotoFinder finder,
                               ChangeHistory history) {
        this(destinations, places, summaries, commons, finder, history, Clock.systemUTC());
    }

    CatalogAdminService(DestinationRepository destinations, PlaceRepository places, PlaceSummaryRepository summaries,
                        CommonsClient commons, PhotoFinder finder, ChangeHistory history, Clock clock) {
        this.destinations = destinations;
        this.places = places;
        this.summaries = summaries;
        this.commons = commons;
        this.finder = finder;
        this.history = history;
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
        Destination saved = destinations.save(destination(id, in, null, editor));
        log(null, saved, Action.CREATED);
        return saved;
    }

    public Destination updateDestination(String id, DestinationInput in, String editor) {
        Destination current = requireDestination(id);
        checkNotStale(current.updatedAt(), in.expectedUpdatedAt(), "destination");
        Destination saved = destinations.save(destination(id, in, current.heroPhoto(), editor));
        log(current, saved, Action.EDITED);
        return saved;
    }

    private Destination destination(String id, DestinationInput in, Photo heroPhoto, String editor) {
        return new Destination(id, text(in.name()), text(in.country()), text(in.state()), text(in.district()), text(in.tagline()),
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
        Place place = place(id, destinationId, in, List.of(), Boolean.TRUE.equals(in.hidden()), editor, List.of());
        places.save(place);
        summaries.save(PlaceSummary.of(place));
        log(null, place, Action.CREATED);
        return place;
    }

    public Place updatePlace(String id, PlaceInput in, String editor) {
        Place current = getPlace(id);
        checkNotStale(current.updatedAt(), in.expectedUpdatedAt(), "place");
        boolean hidden = in.hidden() == null ? !current.publiclyVisible() : in.hidden();
        String destinationId = in.destinationId() == null ? current.destinationId() : in.destinationId();
        boolean moving = !destinationId.equals(current.destinationId());
        if (moving) {
            requireDestination(destinationId);
        }
        Place updated = place(id, destinationId, in, current.photos(), hidden, editor, current.nearby());
        Place saved = log(current, replace(current, updated), moving ? Action.MOVED : Action.EDITED);
        if (moving) {
            unlinkFrom(current.destinationId(), id, editor);
        }
        return saved;
    }

    /**
     * After a place moves to another destination, the places it left behind stop listing it as nearby (nearby links
     * stay within one destination). Each of them gets its own history entry.
     */
    private void unlinkFrom(String destinationId, String movedId, String editor) {
        for (PlaceSummary s : summaries.findByDestinationId(destinationId)) {
            places.findById(s.id()).filter(p -> p.nearby() != null && p.nearby().contains(movedId)).ifPresent(p -> {
                List<String> nearby = p.nearby().stream().filter(n -> !n.equals(movedId)).toList();
                Place unlinked = new Place(p.id(), p.destinationId(), p.name(), p.area(), p.circuit(), p.tags(),
                        p.crowd(), p.duration(), p.overview(), p.whyFamous(), p.bestTime(), p.history(),
                        p.historySourceUrl(), p.notes(), p.mapQuery(), p.officialUrl(), nearby, p.photos(),
                        !p.publiclyVisible(), now(), editor);
                log(p, replace(p, unlinked), Action.EDITED);
            });
        }
    }

    public Place setHidden(String id, boolean hidden, Instant expectedUpdatedAt, String editor) {
        Place current = getPlace(id);
        checkNotStale(current.updatedAt(), expectedUpdatedAt, "place");
        return log(current, replace(current, copy(current, current.photos(), hidden, editor)),
                hidden ? Action.HIDDEN : Action.SHOWN);
    }

    private Place copy(Place current, List<Photo> photos, boolean hidden, String editor) {
        return new Place(current.id(), current.destinationId(), current.name(), current.area(),
                current.circuit(), current.tags(), current.crowd(), current.duration(), current.overview(),
                current.whyFamous(), current.bestTime(), current.history(), current.historySourceUrl(),
                current.notes(), current.mapQuery(), current.officialUrl(), current.nearby(), photos,
                hidden, now(), editor);
    }

    // ---------------------------------------------------------------- photos

    /** A preview of the photo a link points to; nothing is saved. */
    public Photo lookupPhoto(String link) {
        return commons.lookup(link);
    }

    /** Candidate photos for a place that it does not have yet. */
    public List<Suggestion> suggestPlacePhotos(String id) {
        Place p = getPlace(id);
        Destination d = requireDestination(p.destinationId());
        return finder.find(p.name(), d.name(), p.historySourceUrl(),
                p.photos() == null ? List.of() : p.photos().stream().map(Photo::sourceUrl).toList());
    }

    /** Candidate hero photos for a destination, other than its current one. */
    public List<Suggestion> suggestDestinationPhotos(String id) {
        Destination d = requireDestination(id);
        return finder.find(d.name(), d.state(), d.historySourceUrl(),
                d.heroPhoto() == null ? List.of() : List.of(d.heroPhoto().sourceUrl()));
    }

    /** Replace a place's photos with the list given, in that order (the first is the cover). */
    public Place setPhotos(String id, List<PhotoItem> items, Instant expectedUpdatedAt, String editor) {
        Place current = getPlace(id);
        checkNotStale(current.updatedAt(), expectedUpdatedAt, "place");
        List<Photo> photos = resolve(items, current.photos());
        return log(current, replace(current, copy(current, photos, !current.publiclyVisible(), editor)), Action.PHOTOS);
    }

    /** Set or (item null) remove a destination's hero photo. */
    public Destination setHeroPhoto(String id, PhotoItem item, Instant expectedUpdatedAt, String editor) {
        Destination d = requireDestination(id);
        checkNotStale(d.updatedAt(), expectedUpdatedAt, "destination");
        List<Photo> existing = d.heroPhoto() == null ? List.of() : List.of(d.heroPhoto());
        Photo hero = item == null ? null : resolve(List.of(item), existing).getFirst();
        Destination saved = destinations.save(new Destination(d.id(), d.name(), d.country(), d.state(), d.district(), d.tagline(),
                d.summary(), d.bestTime(), d.historySourceUrl(), hero, now(), editor));
        log(d, saved, Action.HERO_PHOTO);
        return saved;
    }

    // ---------------------------------------------------------------- history

    /** Who changed what in this destination; newest first. */
    public List<ChangeHistory.Change> destinationHistory(String id, int limit) {
        requireDestination(id);
        return history.of(ChangeHistory.DESTINATION, id, limit);
    }

    /** Who changed what in this place; newest first. */
    public List<ChangeHistory.Change> placeHistory(String id, int limit) {
        getPlace(id);
        return history.of(ChangeHistory.PLACE, id, limit);
    }

    public List<ChangeHistory.Change> recentChanges(int limit) {
        return history.recent(limit);
    }

    private void log(Destination before, Destination after, Action action) {
        history.record(ChangeHistory.DESTINATION, after.id(), after.name(), after.id(), action, after.updatedBy(),
                after.updatedAt(), Changes.snapshot(before), Changes.snapshot(after));
    }

    private Place log(Place before, Place after, Action action) {
        history.record(ChangeHistory.PLACE, after.id(), after.name(), after.destinationId(), action,
                after.updatedBy(), after.updatedAt(), Changes.snapshot(before), Changes.snapshot(after));
        return after;
    }

    /**
     * Photos already stored (same Commons file) are kept as they are; any other link is looked up on Commons, so
     * the image, author and licence always come from Commons and never from the request. A caption may be edited.
     */
    private List<Photo> resolve(List<PhotoItem> items, List<Photo> existing) {
        List<Photo> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (PhotoItem item : items == null ? List.<PhotoItem>of() : items) {
            if (!seen.add(CommonsLinks.fileTitle(item.sourceUrl()))) {
                throw new IllegalArgumentException("The same photo is in the list twice: " + item.sourceUrl());
            }
            Photo base = (existing == null ? List.<Photo>of() : existing).stream()
                    .filter(p -> CommonsLinks.sameFile(p.sourceUrl(), item.sourceUrl())).findFirst()
                    .orElseGet(() -> commons.lookup(item.sourceUrl()));
            String caption = text(item.caption());
            out.add(caption == null ? base
                    : new Photo(base.url(), caption, base.credit(), base.license(), base.sourceUrl()));
        }
        return out;
    }

    private Place place(String id, String destinationId, PlaceInput in, List<Photo> photos, boolean hidden,
                        String editor, List<String> previousNearby) {
        String name = text(in.name());
        String mapQuery = text(in.mapQuery());
        return new Place(id, destinationId, name, text(in.area()), text(in.circuit()), list(in.tags()),
                text(in.crowd()), text(in.duration()), text(in.overview()), text(in.whyFamous()), text(in.bestTime()),
                text(in.history()), url(in.historySourceUrl(), "historySourceUrl"), text(in.notes()),
                mapQuery == null ? name : mapQuery, url(in.officialUrl(), "officialUrl"),
                nearby(id, destinationId, in.nearby(), previousNearby), photos, hidden, now(), editor);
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

    /**
     * Nearby ids must be other existing places of the same destination; duplicates are dropped. Links the place
     * already had that now point elsewhere (a place that moved, or older data) are dropped instead of refused, so the
     * place can still be saved; a link newly added must be valid.
     */
    private List<String> nearby(String placeId, String destinationId, List<String> ids, List<String> previous) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<String> wanted = new LinkedHashSet<>(ids);
        if (wanted.contains(placeId)) {
            throw new IllegalArgumentException("A place cannot be nearby itself");
        }
        Map<String, String> found = places.findAllById(wanted).stream()
                .collect(Collectors.toMap(Place::id, Place::destinationId));
        Set<String> had = previous == null ? Set.of() : Set.copyOf(previous);
        List<String> stale = wanted.stream().filter(n -> !destinationId.equals(found.get(n)) && had.contains(n)).toList();
        wanted.removeAll(stale);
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
