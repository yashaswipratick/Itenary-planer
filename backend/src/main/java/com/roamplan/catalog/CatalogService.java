package com.roamplan.catalog;

import com.roamplan.common.NotFoundException;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class CatalogService {

    private final DestinationRepository destinations;
    private final PlaceRepository places;
    private final PlaceSummaryRepository summaries;

    public CatalogService(DestinationRepository destinations, PlaceRepository places, PlaceSummaryRepository summaries) {
        this.destinations = destinations;
        this.places = places;
        this.summaries = summaries;
    }

    public List<Destination> listDestinations() {
        return destinations.findAll().stream().sorted(Comparator.comparing(Destination::name)).toList();
    }

    public Destination getDestination(String id) {
        return destinations.findById(id).orElseThrow(() -> new NotFoundException("Unknown destination: " + id));
    }

    /** Public places of a destination, ordered by circuit then name; optional circuit filter and text search. */
    public List<PlaceSummary> listPlaces(String destinationId, String circuit, String query) {
        getDestination(destinationId);
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return summaries.findByDestinationId(destinationId).stream()
                .filter(p -> !Boolean.TRUE.equals(p.hidden()))
                .filter(p -> circuit == null || circuit.isBlank() || circuit.equals(p.circuit()))
                .filter(p -> q.isEmpty() || matches(p, q))
                .toList();
    }

    /** A publicly visible place; hidden places answer 404 like unknown ones. */
    public Place getPlace(String id) {
        return places.findById(id).filter(Place::publiclyVisible)
                .orElseThrow(() -> new NotFoundException("Unknown place: " + id));
    }

    /** Publicly visible places among the ids (unknown and hidden ids are left out). */
    public List<Place> getPlaces(Collection<String> ids) {
        return places.findAllById(ids).stream().filter(Place::publiclyVisible).toList();
    }

    private static boolean matches(PlaceSummary p, String q) {
        return contains(p.name(), q) || contains(p.area(), q) || contains(p.circuit(), q)
                || p.tags().stream().anyMatch(t -> contains(t, q));
    }

    private static boolean contains(String s, String q) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(q);
    }
}
