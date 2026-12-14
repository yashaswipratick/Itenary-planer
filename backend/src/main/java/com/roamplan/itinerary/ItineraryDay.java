package com.roamplan.itinerary;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.UserDefinedType;

@UserDefinedType("itinerary_day")
public record ItineraryDay(
        @Column("day_number") Integer dayNumber,
        @Size(max = 120) String title,
        @Valid @Size(max = 30) List<ItineraryStop> stops) {

    public ItineraryDay {
        stops = stops == null ? List.of() : stops;
    }
}
