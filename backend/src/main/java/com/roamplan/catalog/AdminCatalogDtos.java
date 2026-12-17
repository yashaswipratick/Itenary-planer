package com.roamplan.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Request bodies of the admin catalogue API. Photos have their own requests (links to Wikimedia Commons). */
public final class AdminCatalogDtos {

    /** Lower-case words joined by single hyphens, e.g. "abbey-falls". Ids cannot change after creation. */
    public static final String ID_PATTERN = "^[a-z0-9]+(-[a-z0-9]+)*$";

    private AdminCatalogDtos() {
    }

    /**
     * Create (id required) or edit (id ignored) a destination.
     *
     * @param expectedUpdatedAt on edit: the updatedAt the editor started from; a newer save in between = 409
     */
    public record DestinationInput(
            @Pattern(regexp = ID_PATTERN) @Size(max = 80) String id,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 80) String country,
            @Size(max = 80) String state,
            @Size(max = 120) String district,
            @Size(max = 200) String tagline,
            @Size(max = 4000) String summary,
            @Size(max = 1000) String bestTime,
            @Size(max = 500) String historySourceUrl,
            Instant expectedUpdatedAt) {
    }

    /**
     * Create (id and destinationId required) or edit a place. On edit the id is ignored; a destinationId other than
     * the current one moves the place there (null keeps it where it is).
     *
     * @param nearby ids of other places in the same destination
     */
    public record PlaceInput(
            @Pattern(regexp = ID_PATTERN) @Size(max = 80) String id,
            @Pattern(regexp = ID_PATTERN) @Size(max = 80) String destinationId,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 120) String area,
            @NotBlank @Size(max = 120) String circuit,
            @Size(max = 20) List<@NotBlank @Size(max = 40) String> tags,
            @Size(max = 200) String crowd,
            @Size(max = 120) String duration,
            @Size(max = 2000) String overview,
            @Size(max = 4000) String whyFamous,
            @Size(max = 1000) String bestTime,
            @Size(max = 8000) String history,
            @Size(max = 500) String historySourceUrl,
            @Size(max = 2000) String notes,
            @Size(max = 200) String mapQuery,
            @Size(max = 500) String officialUrl,
            @Size(max = 30) List<@Pattern(regexp = ID_PATTERN) String> nearby,
            Boolean hidden,
            Instant expectedUpdatedAt) {
    }

    /** Show or hide a place without changing anything else. */
    public record VisibilityInput(boolean hidden, Instant expectedUpdatedAt) {
    }

    /** Look up what a pasted Commons link points to, without saving anything. */
    public record PhotoLookupInput(@NotBlank @Size(max = 1000) String link) {
    }

    /**
     * One photo in an ordered list: the Commons link it came from, and optionally a caption of the admin's own.
     * Photos the place already has are kept as stored; new ones are looked up on Commons again when saved.
     */
    public record PhotoItem(@NotBlank @Size(max = 1000) String sourceUrl, @Size(max = 200) String caption) {
    }

    /** Replace a place's photos: the order given is the order shown, and the first one is the cover. */
    public record PhotosInput(@NotNull @Size(max = 20) List<@Valid @NotNull PhotoItem> photos,
                              Instant expectedUpdatedAt) {
    }

    /** Set (photo given) or remove (photo null) a destination's hero photo. */
    public record HeroPhotoInput(@Valid PhotoItem photo, Instant expectedUpdatedAt) {
    }
}
