package com.roamplan.catalog;

import com.roamplan.catalog.AdminCatalogDtos.DestinationInput;
import com.roamplan.catalog.AdminCatalogDtos.HeroPhotoInput;
import com.roamplan.catalog.AdminCatalogDtos.PhotoLookupInput;
import com.roamplan.catalog.AdminCatalogDtos.PhotosInput;
import com.roamplan.catalog.AdminCatalogDtos.PlaceInput;
import com.roamplan.catalog.AdminCatalogDtos.VisibilityInput;
import com.roamplan.history.ChangeHistory;
import com.roamplan.history.ChangeHistory.Change;
import com.roamplan.photos.PhotoFinder.Suggestion;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Catalogue editing. Under /api/admin/**, so only allow-listed admins reach it (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminCatalogController {

    private final CatalogAdminService admin;
    private final ContentGaps gaps;

    public AdminCatalogController(CatalogAdminService admin, ContentGaps gaps) {
        this.admin = admin;
        this.gaps = gaps;
    }

    private static String editor(Jwt jwt) {
        return jwt.getClaimAsString("email").trim().toLowerCase(Locale.ROOT);
    }

    /** All places of a destination, hidden ones included. */
    @GetMapping("/destinations/{id}/places")
    public List<PlaceSummary> places(@PathVariable String id) {
        return admin.listPlaces(id);
    }

    /** A place with all fields, even when hidden. */
    @GetMapping("/places/{id}")
    public Place place(@PathVariable String id) {
        return admin.getPlace(id);
    }

    @PostMapping("/destinations")
    @ResponseStatus(HttpStatus.CREATED)
    public Destination createDestination(@Valid @RequestBody DestinationInput in, @AuthenticationPrincipal Jwt jwt) {
        return admin.createDestination(in, editor(jwt));
    }

    @PutMapping("/destinations/{id}")
    public Destination updateDestination(@PathVariable String id, @Valid @RequestBody DestinationInput in,
                                         @AuthenticationPrincipal Jwt jwt) {
        return admin.updateDestination(id, in, editor(jwt));
    }

    @PostMapping("/places")
    @ResponseStatus(HttpStatus.CREATED)
    public Place createPlace(@Valid @RequestBody PlaceInput in, @AuthenticationPrincipal Jwt jwt) {
        return admin.createPlace(in, editor(jwt));
    }

    @PutMapping("/places/{id}")
    public Place updatePlace(@PathVariable String id, @Valid @RequestBody PlaceInput in,
                             @AuthenticationPrincipal Jwt jwt) {
        return admin.updatePlace(id, in, editor(jwt));
    }

    @PutMapping("/places/{id}/visibility")
    public Place setVisibility(@PathVariable String id, @RequestBody VisibilityInput in,
                               @AuthenticationPrincipal Jwt jwt) {
        return admin.setHidden(id, in.hidden(), in.expectedUpdatedAt(), editor(jwt));
    }

    /** What a pasted Commons link points to (image, caption, author, licence); nothing is saved. */
    @PostMapping("/photos/lookup")
    public Photo lookupPhoto(@Valid @RequestBody PhotoLookupInput in) {
        return admin.lookupPhoto(in.link());
    }

    /** Replace a place's photos; the order given is kept and the first is the cover. */
    @PutMapping("/places/{id}/photos")
    public Place setPhotos(@PathVariable String id, @Valid @RequestBody PhotosInput in,
                           @AuthenticationPrincipal Jwt jwt) {
        return admin.setPhotos(id, in.photos(), in.expectedUpdatedAt(), editor(jwt));
    }

    @PutMapping("/destinations/{id}/hero-photo")
    public Destination setHeroPhoto(@PathVariable String id, @Valid @RequestBody HeroPhotoInput in,
                                    @AuthenticationPrincipal Jwt jwt) {
        return admin.setHeroPhoto(id, in.photo(), in.expectedUpdatedAt(), editor(jwt));
    }

    /** "Find photos": free photos from Wikipedia and Commons that the place does not have yet. Saves nothing. */
    @GetMapping("/places/{id}/photo-suggestions")
    public List<Suggestion> placePhotoSuggestions(@PathVariable String id) {
        return admin.suggestPlacePhotos(id);
    }

    @GetMapping("/destinations/{id}/photo-suggestions")
    public List<Suggestion> destinationPhotoSuggestions(@PathVariable String id) {
        return admin.suggestDestinationPhotos(id);
    }

    /** Most changes returned by one history request. */
    static final int MAX_CHANGES = 200;

    private static int limit(int requested) {
        if (requested < 1 || requested > MAX_CHANGES) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_CHANGES);
        }
        return requested;
    }

    /** The newest edits across the catalogue: who changed what and when. */
    @GetMapping("/changes")
    public List<Change> recentChanges(@RequestParam(defaultValue = "50") int limit) {
        return admin.recentChanges(limit(limit));
    }

    @GetMapping("/destinations/{id}/changes")
    public List<Change> destinationChanges(@PathVariable String id, @RequestParam(defaultValue = "50") int limit) {
        return admin.destinationHistory(id, limit(limit));
    }

    @GetMapping("/places/{id}/changes")
    public List<Change> placeChanges(@PathVariable String id, @RequestParam(defaultValue = "50") int limit) {
        return admin.placeHistory(id, limit(limit));
    }

    /** Destinations and places with missing photos or sourced history, and which gaps are marked "no free source". */
    @GetMapping("/content-gaps")
    public List<ContentGaps.Item> contentGaps() {
        return gaps.list();
    }

    @PutMapping("/destinations/{id}/accepted-gaps/{gap}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acceptDestinationGap(@PathVariable String id, @PathVariable String gap, @AuthenticationPrincipal Jwt jwt) {
        gaps.setAccepted(ChangeHistory.DESTINATION, id, gap, true, editor(jwt));
    }

    @DeleteMapping("/destinations/{id}/accepted-gaps/{gap}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reopenDestinationGap(@PathVariable String id, @PathVariable String gap, @AuthenticationPrincipal Jwt jwt) {
        gaps.setAccepted(ChangeHistory.DESTINATION, id, gap, false, editor(jwt));
    }

    @PutMapping("/places/{id}/accepted-gaps/{gap}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acceptPlaceGap(@PathVariable String id, @PathVariable String gap, @AuthenticationPrincipal Jwt jwt) {
        gaps.setAccepted(ChangeHistory.PLACE, id, gap, true, editor(jwt));
    }

    @DeleteMapping("/places/{id}/accepted-gaps/{gap}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reopenPlaceGap(@PathVariable String id, @PathVariable String gap, @AuthenticationPrincipal Jwt jwt) {
        gaps.setAccepted(ChangeHistory.PLACE, id, gap, false, editor(jwt));
    }
}
