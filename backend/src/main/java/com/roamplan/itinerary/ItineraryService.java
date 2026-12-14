package com.roamplan.itinerary;

import com.roamplan.catalog.CatalogService;
import com.roamplan.catalog.Place;
import com.roamplan.common.ForbiddenException;
import com.roamplan.common.NotFoundException;
import com.roamplan.itinerary.ItineraryDtos.ItineraryListItem;
import com.roamplan.itinerary.ItineraryDtos.ItineraryRequest;
import com.roamplan.itinerary.ItineraryDtos.ItineraryResponse;
import com.roamplan.itinerary.ItineraryDtos.PlanRequest;
import com.roamplan.itinerary.ItineraryDtos.PlanResponse;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.data.cassandra.core.mapping.BasicMapId;
import org.springframework.stereotype.Service;

@Service
public class ItineraryService {

    private final ItineraryRepository itineraries;
    private final ItinerarySummaryRepository summaries;
    private final CatalogService catalog;

    public ItineraryService(ItineraryRepository itineraries, ItinerarySummaryRepository summaries, CatalogService catalog) {
        this.itineraries = itineraries;
        this.summaries = summaries;
        this.catalog = catalog;
    }

    public PlanResponse plan(PlanRequest req) {
        catalog.getDestination(req.destinationId());
        Map<String, Place> found = catalog.getPlaces(req.placeIds()).stream()
                .collect(Collectors.toMap(Place::id, Function.identity()));
        List<String> warnings = new ArrayList<>();
        List<Place> ordered = new ArrayList<>();
        for (String id : req.placeIds()) {
            Place p = found.get(id);
            if (p == null) {
                warnings.add("Skipped unknown place: " + id);
            } else if (!req.destinationId().equals(p.destinationId())) {
                // Allowed (e.g. Kerala-border add-ons to a Coorg trip) but worth flagging.
                ordered.add(p);
                warnings.add(p.name() + " is outside this destination; allow extra travel time.");
            } else {
                ordered.add(p);
            }
        }
        if (ordered.isEmpty()) {
            throw new IllegalArgumentException("None of the selected places exist");
        }
        LocalTime start = LocalTime.parse(req.dayStart() == null ? "09:00" : req.dayStart());
        LocalTime end = LocalTime.parse(req.dayEnd() == null ? "18:00" : req.dayEnd());
        DayPlanner.Result r = DayPlanner.plan(ordered, req.dayCount(), start, end, !Boolean.FALSE.equals(req.includeLunch()));
        warnings.addAll(r.warnings());
        return new PlanResponse(r.days(), warnings);
    }

    public ItineraryResponse create(String ownerId, ItineraryRequest req) {
        requireOwner(ownerId);
        catalog.getDestination(req.destinationId());
        Instant now = Instant.now();
        Itinerary it = new Itinerary(UUID.randomUUID(), ownerId, req.destinationId(), req.title().strip(),
                req.startDate(), req.travellers(), req.notes(), renumber(req.days()), now, now);
        save(it);
        return ItineraryResponse.of(it, ownerId);
    }

    public ItineraryResponse get(UUID id, String callerId) {
        return ItineraryResponse.of(load(id), callerId);
    }

    public List<ItineraryListItem> list(String ownerId) {
        requireOwner(ownerId);
        return summaries.findByOwnerId(ownerId).stream()
                .sorted(Comparator.comparing(ItinerarySummary::updatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(ItineraryListItem::of)
                .toList();
    }

    public ItineraryResponse update(UUID id, String ownerId, ItineraryRequest req) {
        Itinerary existing = loadOwned(id, ownerId);
        catalog.getDestination(req.destinationId());
        Itinerary it = new Itinerary(id, existing.ownerId(), req.destinationId(), req.title().strip(),
                req.startDate(), req.travellers(), req.notes(), renumber(req.days()), existing.createdAt(), Instant.now());
        save(it);
        return ItineraryResponse.of(it, ownerId);
    }

    public void delete(UUID id, String ownerId) {
        Itinerary existing = loadOwned(id, ownerId);
        itineraries.deleteById(id);
        summaries.deleteById(BasicMapId.id("ownerId", existing.ownerId()).with("id", id));
    }

    private void save(Itinerary it) {
        itineraries.save(it);
        summaries.save(ItinerarySummary.of(it));
    }

    private Itinerary load(UUID id) {
        return itineraries.findById(id).orElseThrow(() -> new NotFoundException("Itinerary not found"));
    }

    private Itinerary loadOwned(UUID id, String ownerId) {
        requireOwner(ownerId);
        Itinerary it = load(id);
        if (!ownerId.equals(it.ownerId())) {
            throw new ForbiddenException("Only the creator of this itinerary can change it");
        }
        return it;
    }

    private static void requireOwner(String ownerId) {
        if (ownerId == null || !ownerId.matches("[A-Za-z0-9-]{16,64}")) {
            throw new IllegalArgumentException("Missing or invalid X-Client-Id header");
        }
    }

    private static List<ItineraryDay> renumber(List<ItineraryDay> days) {
        return IntStream.range(0, days.size())
                .mapToObj(i -> new ItineraryDay(i + 1, days.get(i).title(), days.get(i).stops()))
                .toList();
    }
}
