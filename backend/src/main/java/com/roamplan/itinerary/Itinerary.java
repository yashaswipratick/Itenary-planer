package com.roamplan.itinerary;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.Table;

@Table("itineraries")
public record Itinerary(
        @Id UUID id,
        @Column("owner_id") String ownerId,
        @Column("destination_id") String destinationId,
        String title,
        @Column("start_date") LocalDate startDate,
        Integer travellers,
        String notes,
        List<ItineraryDay> days,
        @Column("created_at") Instant createdAt,
        @Column("updated_at") Instant updatedAt) {

    public Itinerary {
        days = days == null ? List.of() : days;
    }

    int stopCount() {
        return days.stream().mapToInt(d -> d.stops().size()).sum();
    }
}
