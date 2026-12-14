package com.roamplan.itinerary;

import com.roamplan.itinerary.ItineraryDtos.ItineraryListItem;
import com.roamplan.itinerary.ItineraryDtos.ItineraryRequest;
import com.roamplan.itinerary.ItineraryDtos.ItineraryResponse;
import com.roamplan.itinerary.ItineraryDtos.PlanRequest;
import com.roamplan.itinerary.ItineraryDtos.PlanResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Itinerary CRUD. There are no user accounts yet: the browser generates a random client id
 * (sent as {@code X-Client-Id}) that identifies the owner. Anyone with an itinerary's id can view it
 * (share links); only the owner can change or delete it.
 */
@RestController
@RequestMapping("/api/itineraries")
public class ItineraryController {

    private static final String CLIENT = "X-Client-Id";
    private final ItineraryService service;

    public ItineraryController(ItineraryService service) {
        this.service = service;
    }

    @PostMapping("/plan")
    public PlanResponse plan(@Valid @RequestBody PlanRequest req) {
        return service.plan(req);
    }

    @GetMapping
    public List<ItineraryListItem> list(@RequestHeader(value = CLIENT, required = false) String owner) {
        return service.list(owner);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ItineraryResponse create(@RequestHeader(value = CLIENT, required = false) String owner,
                                    @Valid @RequestBody ItineraryRequest req) {
        return service.create(owner, req);
    }

    @GetMapping("/{id}")
    public ItineraryResponse get(@PathVariable UUID id, @RequestHeader(value = CLIENT, required = false) String caller) {
        return service.get(id, caller);
    }

    @PutMapping("/{id}")
    public ItineraryResponse update(@PathVariable UUID id, @RequestHeader(value = CLIENT, required = false) String owner,
                                    @Valid @RequestBody ItineraryRequest req) {
        return service.update(id, owner, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @RequestHeader(value = CLIENT, required = false) String owner) {
        service.delete(id, owner);
    }
}
