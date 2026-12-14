package com.roamplan.itinerary;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.UserDefinedType;

/** One stop of a day. {@code placeId} is null for custom stops such as a lunch break. */
@UserDefinedType("itinerary_stop")
public record ItineraryStop(
        @Size(max = 80) @Column("place_id") String placeId,
        @NotBlank @Size(max = 160) String name,
        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "must be HH:mm") @Column("start_time") String startTime,
        @Min(0) @Max(24 * 60) @Column("duration_minutes") Integer durationMinutes,
        @Size(max = 2000) String notes,
        @Size(max = 300) @Column("map_query") String mapQuery,
        Boolean visited) {

    public ItineraryStop {
        visited = Boolean.TRUE.equals(visited);
    }
}
