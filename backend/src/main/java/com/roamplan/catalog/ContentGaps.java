package com.roamplan.catalog;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.PreparedStatement;
import com.roamplan.common.NotFoundException;
import com.roamplan.history.ChangeHistory;
import com.roamplan.history.ChangeHistory.Action;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * What content is missing (photos, sourced history) and which gaps an admin has marked as "no free source", so the
 * list shows only what can still be filled. Marks live in their own table: the catalogue rows are not changed.
 */
@Service
public class ContentGaps {

    /** A kind of missing content. */
    public enum Gap {
        /** A place without photos, or a destination without a hero photo. */
        PHOTOS("Photos"),
        /** A place without history text or its source, or a destination without a history source. */
        HISTORY("History");

        private final String label;

        Gap(String label) {
            this.label = label;
        }

        static Gap parse(String value) {
            try {
                return Gap.valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException | NullPointerException e) {
                throw new IllegalArgumentException("Unknown gap: " + value + " (photos or history)");
            }
        }
    }

    /** One missing piece and what exactly is missing. */
    public record Missing(Gap gap, String detail) {
    }

    /** A destination or place with missing content; {@code accepted} = gaps marked "no free source". */
    public record Item(String entityType, String id, String name, String destinationId, String destinationName,
                       boolean hidden, List<Missing> missing, Set<Gap> accepted) {
    }

    private final DestinationRepository destinations;
    private final PlaceRepository places;
    private final ChangeHistory history;
    private final CqlSession session;
    private final Clock clock;
    private final PreparedStatement selectAll;
    private final PreparedStatement insert;
    private final PreparedStatement delete;

    @Autowired
    public ContentGaps(DestinationRepository destinations, PlaceRepository places, ChangeHistory history,
                       CqlSession session) {
        this(destinations, places, history, session, Clock.systemUTC());
    }

    ContentGaps(DestinationRepository destinations, PlaceRepository places, ChangeHistory history, CqlSession session,
                Clock clock) {
        this.destinations = destinations;
        this.places = places;
        this.history = history;
        this.session = session;
        this.clock = clock;
        selectAll = session.prepare("SELECT entity_type, entity_id, gap FROM accepted_gaps WHERE entity_type = ?");
        insert = session.prepare("INSERT INTO accepted_gaps (entity_type, entity_id, gap, accepted_at, accepted_by) "
                + "VALUES (?, ?, ?, ?, ?)");
        delete = session.prepare("DELETE FROM accepted_gaps WHERE entity_type = ? AND entity_id = ? AND gap = ?");
    }

    /** Every destination and place with missing content: destinations first, then places by destination and name. */
    public List<Item> list() {
        Map<String, Set<Gap>> acceptedDestinations = accepted(ChangeHistory.DESTINATION);
        Map<String, Set<Gap>> acceptedPlaces = accepted(ChangeHistory.PLACE);
        Map<String, String> destinationNames = new HashMap<>();
        List<Item> out = new ArrayList<>();
        List<Destination> all = new ArrayList<>(destinations.findAll());
        all.sort(Comparator.comparing(d -> String.valueOf(d.name())));
        for (Destination d : all) {
            destinationNames.put(d.id(), d.name());
            List<Missing> missing = missing(d);
            if (!missing.isEmpty()) {
                out.add(new Item(ChangeHistory.DESTINATION, d.id(), d.name(), d.id(), d.name(), false, missing,
                        acceptedDestinations.getOrDefault(d.id(), Set.of())));
            }
        }
        List<Place> placeList = new ArrayList<>(places.findAll());
        placeList.sort(Comparator.comparing((Place p) -> String.valueOf(destinationNames.get(p.destinationId())))
                .thenComparing(p -> String.valueOf(p.name())));
        for (Place p : placeList) {
            List<Missing> missing = missing(p);
            if (!missing.isEmpty()) {
                out.add(new Item(ChangeHistory.PLACE, p.id(), p.name(), p.destinationId(),
                        destinationNames.get(p.destinationId()), !p.publiclyVisible(), missing,
                        acceptedPlaces.getOrDefault(p.id(), Set.of())));
            }
        }
        return out;
    }

    /** Mark (or, with accepted false, unmark) a gap as having no free source. */
    public void setAccepted(String entityType, String id, String gapName, boolean accepted, String editor) {
        Gap gap = Gap.parse(gapName);
        String name;
        String destinationId;
        if (ChangeHistory.DESTINATION.equals(entityType)) {
            Destination d = destinations.findById(id).orElseThrow(() -> new NotFoundException("Unknown destination: " + id));
            name = d.name();
            destinationId = d.id();
        } else {
            Place p = places.findById(id).orElseThrow(() -> new NotFoundException("Unknown place: " + id));
            name = p.name();
            destinationId = p.destinationId();
        }
        Set<Gap> before = accepted(entityType).getOrDefault(id, Set.of());
        if (before.contains(gap) == accepted) {
            return; // already so: nothing to change or record
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        if (accepted) {
            session.execute(insert.bind(entityType, id, gap.name(), now, editor));
        } else {
            session.execute(delete.bind(entityType, id, gap.name()));
        }
        Set<Gap> after = EnumSet.noneOf(Gap.class);
        after.addAll(before);
        if (accepted) {
            after.add(gap);
        } else {
            after.remove(gap);
        }
        history.record(entityType, id, name, destinationId, Action.GAPS, editor, now, marks(before), marks(after));
    }

    static List<Missing> missing(Destination d) {
        List<Missing> out = new ArrayList<>();
        if (d.heroPhoto() == null) {
            out.add(new Missing(Gap.PHOTOS, "No hero photo"));
        }
        if (blank(d.historySourceUrl())) {
            out.add(new Missing(Gap.HISTORY, "No history source"));
        }
        return out;
    }

    static List<Missing> missing(Place p) {
        List<Missing> out = new ArrayList<>();
        if (p.photos() == null || p.photos().isEmpty()) {
            out.add(new Missing(Gap.PHOTOS, "No photos"));
        }
        boolean text = !blank(p.history());
        boolean source = !blank(p.historySourceUrl());
        if (!text || !source) {
            out.add(new Missing(Gap.HISTORY, !text && !source ? "No history or source"
                    : !text ? "Source but no history text" : "History without a source"));
        }
        return out;
    }

    private Map<String, Set<Gap>> accepted(String entityType) {
        Map<String, Set<Gap>> out = new HashMap<>();
        session.execute(selectAll.bind(entityType)).forEach(row -> {
            try {
                out.computeIfAbsent(row.getString("entity_id"), k -> EnumSet.noneOf(Gap.class))
                        .add(Gap.valueOf(row.getString("gap")));
            } catch (IllegalArgumentException ignored) {
                // a gap kind no longer known
            }
        });
        return out;
    }

    private static Map<String, String> marks(Set<Gap> gaps) {
        return gaps.isEmpty() ? Map.of()
                : Map.of("noFreeSource", gaps.stream().map(g -> g.label).collect(Collectors.joining(", ")));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
