package com.roamplan.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** Request bodies of the admin catalogue API. Photos are managed separately (issue #9). */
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
            @Size(max = 200) String tagline,
            @Size(max = 4000) String summary,
            @Size(max = 1000) String bestTime,
            @Size(max = 500) String historySourceUrl,
            Instant expectedUpdatedAt) {
    }

    /**
     * Create (id and destinationId required) or edit (both ignored: they cannot change) a place.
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
}
