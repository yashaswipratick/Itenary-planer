package com.roamplan.itinerary;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.cassandra.core.cql.PrimaryKeyType;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKeyColumn;
import org.springframework.data.cassandra.core.mapping.Table;

@Table("itineraries_by_owner")
public record ItinerarySummary(
        @PrimaryKeyColumn(name = "owner_id", ordinal = 0, type = PrimaryKeyType.PARTITIONED) String ownerId,
        @PrimaryKeyColumn(name = "id", ordinal = 1, type = PrimaryKeyType.CLUSTERED) UUID id,
        String title,
        @Column("destination_id") String destinationId,
        @Column("start_date") LocalDate startDate,
        @Column("day_count") Integer dayCount,
        @Column("stop_count") Integer stopCount,
        @Column("updated_at") Instant updatedAt) {

    static ItinerarySummary of(Itinerary i) {
        return new ItinerarySummary(i.ownerId(), i.id(), i.title(), i.destinationId(), i.startDate(),
                i.days().size(), i.stopCount(), i.updatedAt());
    }
}
