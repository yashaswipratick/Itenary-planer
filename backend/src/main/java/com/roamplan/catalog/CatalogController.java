package com.roamplan.catalog;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/destinations")
    public List<Destination> destinations() {
        return catalog.listDestinations();
    }

    @GetMapping("/destinations/{id}")
    public Destination destination(@PathVariable String id) {
        return catalog.getDestination(id);
    }

    @GetMapping("/destinations/{id}/places")
    public List<PlaceSummary> places(@PathVariable String id,
                                     @RequestParam(required = false) String circuit,
                                     @RequestParam(required = false) String q) {
        return catalog.listPlaces(id, circuit, q);
    }

    @GetMapping("/places/{id}")
    public Map<String, Object> place(@PathVariable String id) {
        Place place = catalog.getPlace(id);
        // Resolve nearby ids to names so the client can render links without extra calls.
        List<Map<String, String>> nearby = catalog.getPlaces(place.nearby()).stream()
                .map(n -> Map.of("id", n.id(), "name", n.name()))
                .toList();
        return Map.of("place", place, "nearby", nearby);
    }

    /** Batch lookup, e.g. {@code /api/places?ids=a,b,c}. */
    @GetMapping("/places")
    public List<Place> placesById(@RequestParam List<String> ids) {
        if (ids.size() > 100) {
            throw new IllegalArgumentException("At most 100 ids per request");
        }
        return catalog.getPlaces(new LinkedHashSet<>(ids));
    }
}
